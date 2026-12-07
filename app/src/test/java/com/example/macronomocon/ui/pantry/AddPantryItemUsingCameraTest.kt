package com.example.macronomocon.ui.pantry

import com.example.macronomocon.data.scanner.BarcodeScanner
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import java.time.LocalDate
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** SRS 3.1.6 Add Pantry Item Using Camera (barcode path), including the Figure 3 alternates. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddPantryItemUsingCameraTest {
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
    fun confirmedScannedItemIsSavedWithItsBarcodeThenAddedToThePantry() = runTest(dispatcher) {
        val vm = viewModel(scanner { " ${rice.barcode} " })
        vm.scanBarcode()
        advanceUntilIdle()
        assertEquals(listOf(rice.barcode), fixture.lookups)
        assertTrue(fixture.saved.isEmpty())

        vm.selectIngredient(rice)
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()

        val item = fixture.saved.single()
        assertEquals(rice.barcode, item.ingredient.barcode)
        assertEquals(LocalDate.now().plusDays(7), item.expirationDate)
        assertEquals(listOf(item), fixture.pantry.items)
        assertEquals(listOf(item), vm.state().items)
        assertNull(vm.state().selectedIngredient)
        assertTrue(vm.state().searchResults.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun scannerReturningNullSkipsLookupAndOffersSearch() = runTest(dispatcher) {
        // The user closed the scanner UI or nothing was decoded.
        val vm = viewModel(scanner { null })
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun scannerFailureShowsErrorAndOffersSearch() = runTest(dispatcher) {
        val vm = viewModel(scanner { throw IOException("Play services unavailable") })
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(fixture.lookups.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertEquals(UiMessage.ERROR_IDENTIFY_BARCODE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun malformedScannedCodeIsReportedWithoutTransportAndFallsBack() = runTest(dispatcher) {
        val vm = viewModel()
        for (code in listOf("ABC12345", "123", "012345678901234")) {
            vm.identifyBarcode(code)
            advanceUntilIdle()
            assertEquals(code, UiMessage.ERROR_IDENTIFY_BARCODE, vm.uiState.value.errorMessage)
            assertTrue(code, vm.state().showIngredientSearch)
        }
        assertTrue(fixture.lookups.isEmpty())
    }

    @Test
    fun productWithNoMatchingIngredientOffersSearchWithoutError() = runTest(dispatcher) {
        fixture.lookup = { emptyList() }
        val vm = viewModel(scanner { rice.barcode })
        vm.scanBarcode()
        advanceUntilIdle()
        assertEquals(1, fixture.lookups.size)
        assertTrue(vm.state().searchResults.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun rescanClearsPreviousResultsAndSelection() = runTest(dispatcher) {
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        vm.selectIngredient(rice)
        fixture.lookup = { emptyList() }
        vm.identifyBarcode("98765432")
        advanceUntilIdle()
        assertNull(vm.state().selectedIngredient)
        assertTrue(vm.state().searchResults.isEmpty())
        assertTrue(vm.state().showIngredientSearch)
    }

    @Test
    fun tryAgainBySearchAfterFailedScanAddsTheItem() = runTest(dispatcher) {
        val vm = viewModel(scanner { null })
        vm.scanBarcode()
        advanceUntilIdle()
        vm.searchIngredients(" rice ")
        advanceUntilIdle()
        assertEquals(listOf("rice"), fixture.searches)
        vm.selectIngredient(rice)
        vm.submitStock("2", "cup", "3")
        advanceUntilIdle()
        assertEquals(2.0, fixture.pantry.items.single().quantity, 0.0)
        assertEquals("cups", fixture.pantry.items.single().unit)
    }

    @Test
    fun beginAddingResetsEveryAddField() = runTest(dispatcher) {
        fixture.save = { throw IOException("Offline") }
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        vm.selectIngredient(rice)
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()
        vm.submitStock("0", "g", "7")
        assertTrue(vm.state().invalidStock)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.state().searchResults.isNotEmpty())
        assertEquals(rice, vm.state().selectedIngredient)

        vm.beginAdding()
        val state = vm.state()
        assertTrue(state.searchResults.isEmpty())
        assertNull(state.selectedIngredient)
        assertFalse(state.showIngredientSearch)
        assertFalse(state.invalidStock)
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(fixture.pantry.items.isEmpty())
    }

    @Test
    fun cancellingAfterIdentificationLeavesPantryUnchanged() = runTest(dispatcher) {
        // Figure 3 "cancel addition": the dialog closes and reopening resets the add state.
        val vm = viewModel(scanner { rice.barcode })
        vm.scanBarcode()
        advanceUntilIdle()
        vm.selectIngredient(rice)
        vm.beginAdding()
        advanceUntilIdle()
        assertTrue(fixture.saved.isEmpty())
        assertTrue(fixture.pantry.items.isEmpty())
        assertTrue(vm.state().items.isEmpty())
        assertNull(vm.state().selectedIngredient)
    }

    @Test
    fun saveFailureLeavesSessionPantryUnchangedAndKeepsSelectionForRetry() = runTest(dispatcher) {
        fixture.save = { throw IOException("Offline") }
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        vm.selectIngredient(rice)
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()
        assertTrue(fixture.pantry.items.isEmpty())
        assertTrue(vm.state().items.isEmpty())
        assertEquals(UiMessage.ERROR_ADD_THIS_PANTRY_ITEM, vm.uiState.value.errorMessage)
        assertEquals(rice, vm.state().selectedIngredient)
        assertFalse(vm.uiState.value.isLoading)

        fixture.save = { fixture.saved += it }
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()
        assertEquals(1, fixture.pantry.items.size)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun confirmAddRejectsAnItemForAnotherIngredient() = runTest(dispatcher) {
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        vm.selectIngredient(rice)
        val other = PantryItem(Ingredient("oats", "Oats"), 1.0, "cup", LocalDate.now())
        vm.confirmAdd(other)
        advanceUntilIdle()
        assertEquals(UiMessage.ERROR_ADD_THIS_PANTRY_ITEM, vm.uiState.value.errorMessage)
        assertTrue(fixture.saved.isEmpty())
        assertTrue(fixture.pantry.items.isEmpty())
    }

    @Test
    fun submitStockWithoutSelectionDoesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        assertNull(vm.submitStock("100", "g", "7"))
        advanceUntilIdle()
        assertFalse(vm.state().invalidStock)
        assertTrue(fixture.saved.isEmpty())
    }

    @Test
    fun onlyAnIdentifiedIngredientCanBeSelected() = runTest(dispatcher) {
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        assertThrows(IllegalArgumentException::class.java) {
            vm.selectIngredient(Ingredient("oats", "Oats"))
        }
        assertNull(vm.state().selectedIngredient)
    }

    @Test
    fun signedOutUserGetsAnErrorInsteadOfACrash() = runTest(dispatcher) {
        val vm = viewModel()
        vm.identifyBarcode(rice.barcode)
        advanceUntilIdle()
        vm.selectIngredient(rice)
        fixture.signedIn = null
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()
        assertEquals(UiMessage.ERROR_ADD_THIS_PANTRY_ITEM, vm.uiState.value.errorMessage)
        assertTrue(fixture.saved.isEmpty())
    }
}
