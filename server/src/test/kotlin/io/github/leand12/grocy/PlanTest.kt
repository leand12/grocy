package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.plan.EntriesInput
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.MealPlanCellDto
import io.github.leand12.grocy.plan.RotationCellDto
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.plan.RotationSummaryDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class PlanTest {

    @Test
    fun `refeições do dia`() = loggedInTest {
        val dinner = slot("Jantar", 2)
        val lunch = slot("Almoço", 1)
        assertEquals(listOf("Almoço", "Jantar"), get("/meal-slots").body<List<NamedItemDto>>().map { it.name })
        assertError(HttpStatusCode.Conflict, "duplicate", post("/meal-slots", NamedItemInput("jantar")))

        // Em uso numa alteração pontual, não se apaga
        putOverride("2026-12-24", dinner, EntriesInput(listOf(note("consoada"))))
        assertError(HttpStatusCode.Conflict, "in_use", delete("/meal-slots/$dinner"))
        assertEquals(HttpStatusCode.NoContent, delete("/meal-slots/$lunch").status)
    }

    @Test
    fun `rotações e as entradas de cada refeição`() = loggedInTest {
        val dinner = slot("Jantar", 2)
        val recipe = recipe("Frango assado")
        val milk = createProduct(ProductInput("Leite", dimension = "volume", displayUnitId = unitId("l"))).product.id
        val winter = createRotation(RotationInput("Inverno", weekCount = 2, startsOn = "2026-11-30"))

        // Quarta-feira da semana B: uma receita e uma nota
        val cell = putCell(winter.id, 1, 3, dinner, EntriesInput(listOf(cooked(recipe, "4"), note("com salada"))))
        assertEquals(listOf("recipe" to "4", "note" to null), cell.entries.map { it.kind to it.servings })
        val liter = unitId("l")
        val glass = putCell(winter.id, 0, 1, dinner, EntriesInput(listOf(MealEntryInput("product", productId = milk, qty = "0.25", unitId = liter))))
        assertEquals(listOf("250" to liter), glass.entries.map { it.qty to it.unitId })
        assertEquals(listOf(0 to 1, 1 to 3), get("/meal-rotations/${winter.id}").body<RotationDto>().cells.map { it.week to it.weekday })

        val bad = listOf(
            "invalid_entry" to MealEntryInput("recipe", recipeId = recipe),
            "invalid_entry" to MealEntryInput("recipe", recipeId = recipe, servings = "2", qty = "1"),
            "invalid_entry" to MealEntryInput("note", note = "  "),
            "invalid_entry" to MealEntryInput("product", productId = milk),
            "unit_not_convertible" to MealEntryInput("product", productId = milk, qty = "1", unitId = unitId("pc")),
            "invalid_reference" to cooked(UUID.randomUUID().toString(), "2"),
            "invalid_value" to MealEntryInput("sobremesa", note = "x"),
            "invalid_servings" to cooked(recipe, "0"),
        )
        for ((code, entry) in bad) {
            assertError(HttpStatusCode.BadRequest, code, put("/meal-rotations/${winter.id}/cells/0/1/$dinner", EntriesInput(listOf(entry))))
        }
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/meal-rotations/${winter.id}/cells/2/1/$dinner", EntriesInput(emptyList())))
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/meal-rotations/${winter.id}/cells/0/8/$dinner", EntriesInput(emptyList())))
        assertError(HttpStatusCode.NotFound, "meal_slot_not_found", put("/meal-rotations/${winter.id}/cells/0/1/${UUID.randomUUID()}", EntriesInput(emptyList())))
        assertError(HttpStatusCode.NotFound, "rotation_not_found", put("/meal-rotations/${UUID.randomUUID()}/cells/0/1/$dinner", EntriesInput(emptyList())))

        // Encolher o ciclo só depois de esvaziar a semana B
        val oneWeek = RotationInput("Inverno", weekCount = 1, startsOn = "2026-11-30")
        assertError(HttpStatusCode.Conflict, "rotation_weeks_in_use", put("/meal-rotations/${winter.id}", oneWeek))
        putCell(winter.id, 1, 3, dinner, EntriesInput(emptyList()))
        assertEquals(1, put("/meal-rotations/${winter.id}", oneWeek).body<RotationDto>().weekCount)

        assertError(HttpStatusCode.BadRequest, "invalid_starts_on", post("/meal-rotations", RotationInput("Terça", 1, "2026-12-01")))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/meal-rotations", RotationInput("Longa", 9, "2026-11-30")))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/meal-rotations", RotationInput("Curta", 1, "2026-11-30", endsOn = "2026-11-30")))
    }

    @Test
    fun `uma rotação nova fecha a anterior que não tinha fim`() = loggedInTest {
        val winter = createRotation(RotationInput("Inverno", 3, "2026-11-30")).id
        val summer = createRotation(RotationInput("Verão", 2, "2027-06-07")).id
        assertEquals(
            listOf(RotationSummaryDto(winter, "Inverno", 3, "2026-11-30", "2027-06-07"), RotationSummaryDto(summer, "Verão", 2, "2027-06-07", null)),
            get("/meal-rotations").body<List<RotationSummaryDto>>(),
        )

        // Outra sobreposição é recusada, e nada muda
        assertError(HttpStatusCode.Conflict, "rotation_overlap", post("/meal-rotations", RotationInput("Natal", 1, "2026-12-21", endsOn = "2027-01-04")))
        assertError(HttpStatusCode.Conflict, "rotation_overlap", put("/meal-rotations/$winter", RotationInput("Inverno", 3, "2026-11-30")))
        assertEquals(2, get("/meal-rotations").body<List<RotationSummaryDto>>().size)

        assertEquals(HttpStatusCode.NoContent, delete("/meal-rotations/$summer").status)
        assertError(HttpStatusCode.NotFound, "rotation_not_found", get("/meal-rotations/$summer"))
    }

    @Test
    fun `o plano de cada data vem da alteração pontual ou da rotação ativa`() = loggedInTest {
        val lunch = slot("Almoço", 1)
        val dinner = slot("Jantar", 2)
        val recipe = recipe("Frango assado")
        val winter = createRotation(RotationInput("Inverno", weekCount = 2, startsOn = "2026-11-30", endsOn = "2026-12-21")).id
        putCell(winter, 0, 1, dinner, EntriesInput(listOf(cooked(recipe, "4"))))
        putCell(winter, 1, 1, dinner, EntriesInput(listOf(note("peixe"))))
        putCell(winter, 1, 1, lunch, EntriesInput(listOf(note("sopa"))))

        // Segundas-feiras: semana A, semana B (almoço antes do jantar) e outra vez A; depois do fim, nada
        assertEquals(
            listOf(
                Cell("2026-11-30", dinner, "rotation", 0),
                Cell("2026-12-07", lunch, "rotation", 1),
                Cell("2026-12-07", dinner, "rotation", 1),
                Cell("2026-12-14", dinner, "rotation", 0),
            ),
            plan("2026-11-30", "2026-12-27").map { it.toCell() },
        )
        assertEquals(listOf(winter), plan("2026-11-30", "2026-11-30").map { it.rotationId })

        // Jantar fora numa segunda, e um almoço só nessa terça
        putOverride("2026-12-07", dinner, EntriesInput(emptyList()))
        putOverride("2026-12-08", lunch, EntriesInput(listOf(note("restos"))))
        val week = plan("2026-12-07", "2026-12-08")
        assertEquals(
            listOf(Cell("2026-12-07", lunch, "rotation", 1), Cell("2026-12-07", dinner, "override", null), Cell("2026-12-08", lunch, "override", null)),
            week.map { it.toCell() },
        )
        assertEquals(listOf(0, 1), week.drop(1).map { it.entries.size })

        // Apagar a alteração volta à rotação
        assertEquals(HttpStatusCode.NoContent, delete("/meal-plan/2026-12-07/$dinner").status)
        assertEquals("peixe", plan("2026-12-07", "2026-12-07").single { it.slotId == dinner }.entries.single().note)
        assertError(HttpStatusCode.NotFound, "override_not_found", delete("/meal-plan/2026-12-07/$dinner"))

        assertError(HttpStatusCode.BadRequest, "invalid_range", get("/meal-plan?from=2026-12-01&to=2027-02-01"))
        assertError(HttpStatusCode.BadRequest, "invalid_range", get("/meal-plan?from=2026-12-08&to=2026-12-07"))
        assertError(HttpStatusCode.BadRequest, "invalid_date", get("/meal-plan?to=2026-12-07"))
        assertError(HttpStatusCode.NotFound, "meal_slot_not_found", put("/meal-plan/2026-12-07/${UUID.randomUUID()}", EntriesInput(emptyList())))
    }

    @Test
    fun `o plano exige autenticação`() = apiTest {
        firstUserToken()
        for (path in listOf("/meal-slots", "/meal-rotations", "/meal-plan?from=2026-12-01&to=2026-12-07")) {
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1$path").status, path)
        }
    }
}

private data class Cell(val date: String, val slotId: String, val source: String, val week: Int?)

private fun MealPlanCellDto.toCell() = Cell(date, slotId, source, week)

private fun note(text: String) = MealEntryInput("note", note = text)

private fun cooked(recipeId: String, servings: String) = MealEntryInput("recipe", recipeId = recipeId, servings = servings)

private suspend fun LoggedInApi.slot(name: String, sortOrder: Int): String = post("/meal-slots", NamedItemInput(name, sortOrder)).body<NamedItemDto>().id

private suspend fun LoggedInApi.recipe(name: String): String = post("/recipes", RecipeInput(name, servings = "4")).body<RecipeDto>().id

private suspend fun LoggedInApi.createRotation(input: RotationInput): RotationDto {
    val response = post("/meal-rotations", input)
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.putCell(rotation: String, week: Int, weekday: Int, slot: String, input: EntriesInput): RotationCellDto {
    val response = put("/meal-rotations/$rotation/cells/$week/$weekday/$slot", input)
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.putOverride(date: String, slot: String, input: EntriesInput): MealPlanCellDto {
    val response = put("/meal-plan/$date/$slot", input)
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}

private suspend fun LoggedInApi.plan(from: String, to: String): List<MealPlanCellDto> {
    val response = get("/meal-plan?from=$from&to=$to")
    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
    return response.body()
}
