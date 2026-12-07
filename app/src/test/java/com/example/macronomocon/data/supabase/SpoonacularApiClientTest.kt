package com.example.macronomocon.data.supabase

import com.example.macronomocon.domain.model.Ingredient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.Functions
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SRS 3.1.6: barcode identification through the `spoonacular` Edge Function. */
class SpoonacularApiClientTest {
    private val barcode = "012345678905"
    private val bodies = mutableListOf<JsonObject>()

    private fun body(request: HttpRequestData): JsonObject = Json.parseToJsonElement(
        (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
    ).jsonObject

    private fun MockRequestHandleScope.json(
        text: String,
        status: HttpStatusCode = HttpStatusCode.OK
    ) = respond(text, status, headersOf("Content-Type", "application/json"))

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.content

    private suspend fun lookUp(
        reply: MockRequestHandleScope.(action: String?) -> HttpResponseData
    ): Result<List<Ingredient>> {
        val engine = MockEngine { request ->
            assertEquals("/functions/v1/spoonacular", request.url.encodedPath)
            val body = body(request)
            bodies += body
            reply(body.text("action"))
        }
        val client = createSupabaseClient("https://example.test", "test-key") {
            httpEngine = engine
            install(Functions)
        }
        return try {
            runCatching { SpoonacularApiClient(client).lookupBarcode(barcode) }
        } finally {
            client.close()
        }
    }

    @Test
    fun lookupChainsUpcThenIngredientSearchByBreadcrumb() = runTest {
        val result = lookUp { action ->
            when (action) {
                "upc" -> json(
                    """{"title": "Brand Brown Rice 2lb", "breadcrumbs": ["brown rice"]}"""
                )
                else -> json(
                    """{"results": [{"id": 20040, "name": "brown rice", "aisle": "Pasta and Rice"}]}"""
                )
            }
        }
        val ingredients = result.getOrThrow()
        assertEquals(2, bodies.size)
        assertEquals("upc", bodies[0].text("action"))
        assertEquals(barcode, bodies[0].text("upc"))
        assertEquals("ingredients", bodies[1].text("action"))
        assertEquals("brown rice", bodies[1].text("query"))
        assertEquals("20040", ingredients.single().ingredientId)
        assertEquals(barcode, ingredients.single().barcode)
    }

    @Test
    fun unknownProductReturnsNoIngredientsWithoutASecondCall() = runTest {
        val result = lookUp { json("""{"error": "not_found"}""", HttpStatusCode.NotFound) }
        assertTrue(result.getOrThrow().isEmpty())
        assertEquals(1, bodies.size)
    }

    @Test
    fun productWithoutTitleOrBreadcrumbsReturnsNoIngredients() = runTest {
        val result = lookUp { json("""{"title": " ", "breadcrumbs": []}""") }
        assertTrue(result.getOrThrow().isEmpty())
        assertEquals(listOf("upc"), bodies.map { it.text("action") })
    }

    @Test
    fun quotaOrServerErrorsPropagateSoTheScreenCanOfferSearch() = runTest {
        for (status in listOf(HttpStatusCode.TooManyRequests, HttpStatusCode.BadGateway)) {
            bodies.clear()
            val result = lookUp { json("""{"error": "upstream"}""", status) }
            assertTrue(status.toString(), result.exceptionOrNull() is RestException)
            assertEquals(1, bodies.size)
        }
    }
}
