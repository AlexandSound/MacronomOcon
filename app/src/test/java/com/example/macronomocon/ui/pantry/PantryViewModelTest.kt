package com.example.macronomocon.ui.pantry

import com.example.macronomocon.data.api.IngredientApiClient
import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.IngredientRepository
import com.example.macronomocon.data.scanner.BarcodeScanner
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PantryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val ingredient =
        Ingredient("rice", "Rice", "0123456789012")
    private var lookup: suspend () -> List<Ingredient> = { listOf(ingredient) }
    private val api = object : IngredientApiClient {
        override suspend fun lookupBarcode(barcode: String): List<Ingredient> = lookup()
        override suspend fun searchIngredients(query: String): List<Ingredient> = listOf(ingredient)
    }
    private val pantry = Pantry()
    private val user = User("user", "a@example.com", "A", pantry = pantry)
    private val saved = mutableListOf<PantryItem>()
    private val deleted = mutableListOf<PantryItem>()
    private var mealFailure = false
    private var mealCommits = 0
    private var serverPantry: List<PantryItem>? = null
    private var pantryLoadFailure = false
    private val accounts = object : AccountRepository {
        override suspend fun register(email: String, password: String) = Unit
        override suspend fun authenticate(email: String, password: String) =
            AuthenticationResult.SignedIn(user)
        override suspend fun verifyOtp(code: String) = user
        override suspend fun signOut() = Unit
        override suspend fun findUser() = user
        override suspend fun saveUser(user: User) = user
        override suspend fun savePreferences(preferences: UserPreferences) = user
        override suspend fun deleteUser() = Unit
        override suspend fun loadPantryItems(): List<PantryItem> {
            if (pantryLoadFailure) throw IOException("Offline")
            return serverPantry ?: pantry.items
        }
        override suspend fun savePantryItem(item: PantryItem) {
            saved += item
        }
        override suspend fun deletePantryItem(item: PantryItem) {
            deleted += item
        }
        override suspend fun commitMeal(
            before: List<PantryItem>,
            after: List<PantryItem>
        ): List<PantryItem> {
            mealCommits++
            if (mealFailure) throw IOException("Inventory conflict")
            return after
        }
        override suspend fun loadComments(recipeId: String): List<Comment> = emptyList()
        override suspend fun publishComment(
            recipeId: String,
            text: String,
            imageUrl: String?
        ): Comment = error("Comments are not used by the pantry")
        override suspend fun deleteComment(comment: Comment) = Unit
        override suspend fun likeComment(comment: Comment) = comment
    }
    private val factory = object : IngredientApiFactory {
        override fun createClient(): IngredientApiClient = api
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun meal() = Recipe(
        "rice", "Rice", listOf("Cook"), 1, 1, Difficulty.EASY, MealType.DINNER, "", emptyList(),
        listOf(RecipeIngredient(ingredient, 20.0, "g"))
    )

    @Test
    fun failedAtomicCommitLeavesSessionStockUntouched() = runTest(dispatcher) {
        user.addPantryItem(PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(2)))
        mealFailure = true
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.recordMeal(meal()).join()
        assertEquals(100.0, user.pantry.items.single().quantity, 0.0)
        assertEquals(1, mealCommits)
        assertTrue(saved.isEmpty() && deleted.isEmpty())
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
    }

    @Test
    fun rejectedMealAfterChangeElsewhereShowsLatestServerStock() = runTest(dispatcher) {
        val stale = PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(2))
        user.addPantryItem(stale)
        serverPantry = listOf(stale.copy(quantity = 80.0))
        mealFailure = true
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.recordMeal(meal()).join()
        assertEquals(80.0, user.pantry.items.single().quantity, 0.0)
        assertEquals(80.0, vm.uiState.value.data.items.single().quantity, 0.0)
        assertEquals(1, mealCommits)
        assertEquals(UiMessage.ERROR_PANTRY_CHANGED, vm.uiState.value.errorMessage)
    }

    @Test
    fun rejectedMealWithFailedReloadKeepsStockAndGenericError() = runTest(dispatcher) {
        user.addPantryItem(PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(2)))
        mealFailure = true
        pantryLoadFailure = true
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.recordMeal(meal()).join()
        assertEquals(100.0, user.pantry.items.single().quantity, 0.0)
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
    }

    @Test
    fun successfulMealUsesOneCommitAndAppliesReturnedInventory() = runTest(dispatcher) {
        user.addPantryItem(PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(2)))
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.recordMeal(meal()).join()
        assertEquals(80.0, user.pantry.items.single().quantity, 0.0)
        assertEquals(1, mealCommits)
        assertTrue(saved.isEmpty() && deleted.isEmpty())
    }

    @Test
    fun failedBarcodeLookupAllowsSearchSelectionAndConfirmation() = runTest(dispatcher) {
        lookup = { throw IOException("offline") }
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.identifyBarcode(ingredient.barcode)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.data.showIngredientSearch)
        assertEquals(UiMessage.ERROR_IDENTIFY_BARCODE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        vm.searchIngredients("rice")
        advanceUntilIdle()
        vm.selectIngredient(ingredient)
        val item =
            PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(2))
        vm.confirmAdd(item)
        advanceUntilIdle()
        assertEquals(listOf(item), vm.uiState.value.data.items)
        assertEquals(listOf(item), saved)
        assertNull(vm.uiState.value.data.selectedIngredient)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun missingOrUnmatchedCodeEnablesFallback() = runTest(dispatcher) {
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.identifyBarcode(null)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.data.showIngredientSearch)
        lookup = { emptyList() }
        vm.identifyBarcode(ingredient.barcode)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.data.showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun successfulLookupWaitsForConfirmationBeforeAddingStock() = runTest(dispatcher) {
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.identifyBarcode(ingredient.barcode)
        advanceUntilIdle()
        assertEquals(listOf(ingredient), vm.uiState.value.data.searchResults)
        assertTrue(pantry.items.isEmpty())
        assertFalse(vm.uiState.value.data.showIngredientSearch)
    }

    @Test
    fun cancellationIsNotReportedAsScanFailure() = runTest(dispatcher) {
        lookup = { throw CancellationException() }
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.identifyBarcode(ingredient.barcode)
        advanceUntilIdle()
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.data.showIngredientSearch)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun injectedScannerAdapterFeedsLookupAndInvalidStockIsReportedInState() = runTest(dispatcher) {
        val scanner = object : BarcodeScanner {
            override suspend fun scan(): String = ingredient.barcode
        }
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory), scanner)
        vm.scanBarcode()
        advanceUntilIdle()
        assertEquals(listOf(ingredient), vm.uiState.value.data.searchResults)
        vm.selectIngredient(ingredient)
        assertNull(vm.submitStock("0", "g", "7"))
        assertTrue(vm.uiState.value.data.invalidStock)
        assertTrue(pantry.items.isEmpty())
        vm.submitStock("100", "g", "7")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.data.invalidStock)
        assertEquals(100.0, pantry.items.single().quantity, 0.0)
    }

    @Test
    fun missingScannerFallsBackToSearch() = runTest(dispatcher) {
        val vm = PantryViewModel({ user }, accounts, IngredientRepository(factory))
        vm.scanBarcode()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.data.showIngredientSearch)
        assertNull(vm.uiState.value.errorMessage)
    }
}
