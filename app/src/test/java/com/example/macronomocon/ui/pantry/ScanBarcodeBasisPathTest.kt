package com.example.macronomocon.ui.pantry

import com.example.macronomocon.data.scanner.BarcodeScanner
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Basis path testing for PantryViewModel.scanBarcode and the lookUpBarcode it runs (SRS 3.1.6
 * Add pantry item using camera). Exceptions escaping lookUpBarcode are turned into
 * UiMessage.ERROR_IDENTIFY_BARCODE by StateViewModel.action.
 *
 * Flow graph nodes (line numbers in PantryViewModel.kt; readBarcode() at 79 runs the lambda
 * passed at 62):
 *   71  clear results, selection and search
 *   79  readBarcode() throws                false -> 62, true -> 90
 *   62  scanner?.scan(), scanner is null    true -> 80 (barcode null), false -> scan()
 *   80  barcode == null                     true -> 83, false -> 85
 *   83  results = emptyList()
 *   85  ingredients.findByBarcode throws    false -> 87, true -> 90
 *   87  publish results, showIngredientSearch = results.isEmpty() (a value, not a branch)
 *   90  exception is CancellationException  true -> 91, false -> 92
 *   91  rethrow cancellation (job cancelled, no error shown)
 *   92  catch any other Exception
 *   93  showIngredientSearch = true
 *   94  rethrow failure (error shown)
 *   E   return normally
 * Cyclomatic complexity V(G) = 5 decision nodes + 1 = 6
 *
 * Independent paths:
 *   P1: 71 -> 79 -> 62 (no scanner) -> 80 -> 83 -> 87 -> E
 *       -> p1_noScannerOffersSearchWithoutLookup
 *   P2: 71 -> 79 -> 62 (scanner) -> 80 -> 83 -> 87 -> E
 *       -> p2_scannerDecodesNothingOffersSearchWithoutLookup
 *   P3: 71 -> 79 -> 62 (scanner) -> 80 -> 85 -> 87 -> E
 *       -> p3_scannedCodeShowsMatchingIngredients
 *   P4: 71 -> 79 -> 62 (scanner) -> 80 -> 85 -> 90 -> 92 -> 93 -> 94
 *       -> p4_invalidScannedCodeShowsErrorAndOffersSearch
 *   P5: 71 -> 79 -> 90 -> 92 -> 93 -> 94
 *       -> p5_scannerFailureShowsErrorAndOffersSearch
 *   P6: 71 -> 79 -> 90 -> 91
 *       -> p6_cancelledScanRethrowsWithoutError
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScanBarcodeBasisPathTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = PantryFixture()
    private val rice = fixture.rice

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun scanner(scan: suspend () -> String?) = object : BarcodeScanner {
        override suspend fun scan(): String? = scan()
    }

    private fun viewModel(scanner: BarcodeScanner? = null) =
        PantryViewModel({ fixture.signedIn }, fixture.accounts, fixture.ingredients, scanner)

    private fun PantryViewModel.state() = uiState.value.data

    @Test
    fun p1_noScannerOffersSearchWithoutLookup() = runTest(dispatcher) {
        val vm = viewModel()
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().searchResults.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun p2_scannerDecodesNothingOffersSearchWithoutLookup() = runTest(dispatcher) {
        val vm = viewModel(scanner { null })
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p3_scannedCodeShowsMatchingIngredients() = runTest(dispatcher) {
        val vm = viewModel(scanner { rice.barcode })
        vm.scanBarcode()
        advanceUntilIdle()
        assertEquals(listOf(rice.barcode), fixture.lookups)
        assertEquals(listOf(rice), vm.state().searchResults)
        assertFalse(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun p4_invalidScannedCodeShowsErrorAndOffersSearch() = runTest(dispatcher) {
        val vm = viewModel(scanner { "ABC12345" })
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertEquals(UiMessage.ERROR_IDENTIFY_BARCODE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p5_scannerFailureShowsErrorAndOffersSearch() = runTest(dispatcher) {
        val vm = viewModel(scanner { throw IOException("Play services unavailable") })
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertEquals(UiMessage.ERROR_IDENTIFY_BARCODE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p6_cancelledScanRethrowsWithoutError() = runTest(dispatcher) {
        val vm = viewModel(scanner { throw CancellationException("Scanner closed") })
        val job = vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(job.isCancelled)
        assertTrue(fixture.lookups.isEmpty())
        assertFalse(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }
}
