package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.ApiError
import io.github.leand12.grocy.auth.ChangePasswordRequest
import io.github.leand12.grocy.auth.DeviceLoginRequest
import io.github.leand12.grocy.auth.DeviceLoginResponse
import io.github.leand12.grocy.auth.DisabledRequest
import io.github.leand12.grocy.auth.MeResponse
import io.github.leand12.grocy.auth.NewUserRequest
import io.github.leand12.grocy.auth.SetupRequest
import io.github.leand12.grocy.auth.SetupStatus
import io.github.leand12.grocy.auth.TokenDto
import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.auth.WebLoginRequest
import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.BarcodeLookupDto
import io.github.leand12.grocy.catalog.CategoryDetailDto
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.UnitInput
import io.github.leand12.grocy.images.ImageDto
import io.github.leand12.grocy.off.OffSuggestionDto
import io.github.leand12.grocy.plan.EntriesInput
import io.github.leand12.grocy.plan.MealPlanCellDto
import io.github.leand12.grocy.plan.RotationCellDto
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.plan.RotationSummaryDto
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.shopping.RefreshInput
import io.github.leand12.grocy.shopping.RefreshResultDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ApplyResultDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import io.github.leand12.grocy.stock.FreezeInput
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.TransferInput
import io.github.leand12.grocy.sync.PushInput
import io.github.leand12.grocy.sync.PushResultDto
import io.github.leand12.grocy.sync.SyncChangesDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** O servidor respondeu com um erro da API; o cliente traduz pelo [code] (docs/autenticacao.md, Erros). */
class ApiFailure(val status: Int, val code: String, message: String) : Exception(message)

/** O servidor não respondeu: sem rede, um endereço errado ou o servidor em baixo. */
class NetworkFailure(cause: Throwable) : Exception(cause.message, cause)

/** O token deixou de valer: foi revogado, expirou ou o utilizador foi desativado. */
class SessionExpired : Exception("A sessão terminou")

/** Um campo novo no servidor não pode partir uma app que ainda não o conhece. */
internal val ApiJson = Json { ignoreUnknownKeys = true }

/**
 * Os pedidos à API de uma casa. No telemóvel vai o token em `Authorization`; na web, o browser
 * manda sozinho o cookie da sessão, e [token] devolve null. [http] tem de vir de [Api.client].
 */
class Api(private val http: HttpClient, val baseUrl: String, private val token: () -> String? = { null }) {

    companion object {
        /** Configura o cliente HTTP uma só vez: os pedidos da app partilham-no, e com ele o cookie da web. */
        fun client(http: HttpClient): HttpClient = http.config {
            install(ContentNegotiation) { json(ApiJson) }
            expectSuccess = false
        }
    }

    suspend fun setupStatus(): SetupStatus = call { get(url("/api/v1/setup")) }.body()

    suspend fun setup(request: SetupRequest): UserDto = call { post(url("/api/v1/setup")) { json(request) } }.body()

    suspend fun deviceLogin(request: DeviceLoginRequest): DeviceLoginResponse =
        call { post(url("/api/v1/auth/login")) { json(request) } }.body()

    suspend fun webLogin(request: WebLoginRequest): MeResponse = call { post(url("/api/v1/auth/web/login")) { json(request) } }.body()

    suspend fun me(): MeResponse = call { get(url("/api/v1/auth/me")) { auth() } }.body()

    suspend fun logout() {
        call { post(url("/api/v1/auth/logout")) { auth() } }
    }

    /** Revoga os outros tokens da pessoa; o que fez o pedido continua a valer. */
    suspend fun changePassword(request: ChangePasswordRequest) {
        call { put(url("/api/v1/auth/password")) { auth(); json(request) } }
    }

    /** Os dispositivos e as sessões web ativos de quem entrou, com `current` no deste pedido. */
    suspend fun tokens(): List<TokenDto> = call { get(url("/api/v1/auth/tokens")) { auth() } }.body()

    suspend fun revokeToken(id: String) {
        call { delete(url("/api/v1/auth/tokens/$id")) { auth() } }
    }

    suspend fun users(): List<UserDto> = call { get(url("/api/v1/users")) { auth() } }.body()

    suspend fun createUser(request: NewUserRequest): UserDto = call { post(url("/api/v1/users")) { auth(); json(request) } }.body()

    suspend fun setUserDisabled(id: String, disabled: Boolean): UserDto =
        call { put(url("/api/v1/users/$id/disabled")) { auth(); json(DisabledRequest(disabled)) } }.body()

    suspend fun pull(since: Long): SyncChangesDto = call { get(url("/sync")) { auth(); parameter("since", since) } }.body()

    suspend fun mealSlots(): List<NamedItemDto> = call { get(url("/api/v1/meal-slots")) { auth() } }.body()

    /** [path] é `/meal-slots`, `/locations` ou `/stores`; as categorias têm as suas. */
    suspend fun createNamed(path: String, input: NamedItemInput): NamedItemDto =
        call { post(url("/api/v1$path")) { auth(); json(input) } }.body()

    /** Uma categoria: representação completa, com a de cima, as regras e as sugestões (docs/catalogo.md, Categorias). */
    suspend fun createCategory(input: CategoryInput): CategoryDetailDto =
        call { post(url("/api/v1/categories")) { auth(); json(input) } }.body()

    suspend fun updateCategory(id: String, input: CategoryInput): CategoryDetailDto =
        call { put(url("/api/v1/categories/$id")) { auth(); json(input) } }.body()

    suspend fun createShoppingList(name: String): ShoppingListDto = createList(buildJsonObject { put("name", name) })

    suspend fun push(input: PushInput): PushResultDto = call { post(url("/sync/push")) { auth(); json(input) } }.body()

    // As escritas da web nas listas: o corpo só leva os campos que mudam (docs/lista-de-compras.md).
    suspend fun createList(fields: JsonObject): ShoppingListDto = call { post(url("/api/v1/shopping-lists")) { auth(); json(fields) } }.body()

    suspend fun patchList(id: String, fields: JsonObject): ShoppingListDto =
        call { patch(url("/api/v1/shopping-lists/$id")) { auth(); json(fields) } }.body()

    suspend fun deleteList(id: String) {
        call { delete(url("/api/v1/shopping-lists/$id")) { auth() } }
    }

    suspend fun createItem(fields: JsonObject): ShoppingListItemDto =
        call { post(url("/api/v1/shopping-list-items")) { auth(); json(fields) } }.body()

    suspend fun patchItem(id: String, fields: JsonObject): ShoppingListItemDto =
        call { patch(url("/api/v1/shopping-list-items/$id")) { auth(); json(fields) } }.body()

    suspend fun deleteItem(id: String) {
        call { delete(url("/api/v1/shopping-list-items/$id")) { auth() } }
    }

    /** Aplica ao stock os itens riscados de todas as listas, nas versões que a app está a mostrar. */
    suspend fun apply(input: ApplyInput): ApplyResultDto = call { post(url("/api/v1/shopping-lists/apply")) { auth(); json(input) } }.body()

    suspend fun undo(batchId: String): BatchDto = call { post(url("/api/v1/stock/batches/$batchId/undo")) { auth() } }.body()

    /** Substitui a validade, a data de compra, a loja, o código e a nota do lote: um campo em falta fica vazio. */
    suspend fun updateLot(id: String, input: LotInput): LotDto = call { put(url("/api/v1/stock/lots/$id")) { auth(); json(input) } }.body()

    /** Grava as definições da casa inteiras. */
    suspend fun putSettings(settings: SettingsDto): SettingsDto = call { put(url("/api/v1/settings")) { auth(); json(settings) } }.body()

    // As operações de stock respondem com o batch, para o "Desfazer" (docs/stock.md, Operações).
    suspend fun purchase(input: PurchaseInput): BatchDto = call { post(url("/api/v1/stock/purchase")) { auth(); json(input) } }.body()

    suspend fun consume(input: ConsumeInput): BatchDto = call { post(url("/api/v1/stock/consume")) { auth(); json(input) } }.body()

    suspend fun open(input: OpenInput): BatchDto = call { post(url("/api/v1/stock/open")) { auth(); json(input) } }.body()

    suspend fun freeze(input: FreezeInput): BatchDto = call { post(url("/api/v1/stock/freeze")) { auth(); json(input) } }.body()

    suspend fun thaw(input: FreezeInput): BatchDto = call { post(url("/api/v1/stock/thaw")) { auth(); json(input) } }.body()

    suspend fun transfer(input: TransferInput): BatchDto = call { post(url("/api/v1/stock/transfer")) { auth(); json(input) } }.body()

    suspend fun adjust(input: AdjustInput): BatchDto = call { post(url("/api/v1/stock/adjust")) { auth(); json(input) } }.body()

    /** O histórico, do mais recente para o mais antigo. */
    suspend fun batches(limit: Int): List<BatchDto> = call { get(url("/api/v1/stock/batches")) { auth(); parameter("limit", limit) } }.body()

    /** O produto e a embalagem de um código lido; um código desconhecido dá `404 barcode_not_found`. */
    suspend fun barcode(code: String): BarcodeLookupDto = call { get(url("/api/v1/barcodes/${code.encodeURLPathPart()}")) { auth() } }.body()

    suspend fun createProduct(input: ProductInput): ProductDetailDto = call { post(url("/api/v1/products")) { auth(); json(input) } }.body()

    suspend fun createBarcode(productId: String, input: BarcodeInput): BarcodeDto =
        call { post(url("/api/v1/products/$productId/barcodes")) { auth(); json(input) } }.body()

    // O catálogo (docs/catalogo.md). As edições não precisam da resposta: um pull traz o resultado.
    suspend fun updateProduct(id: String, input: ProductInput) {
        call { put(url("/api/v1/products/$id")) { auth(); json(input) } }
    }

    suspend fun setProductArchived(id: String, archived: Boolean) {
        call { put(url("/api/v1/products/$id/archived")) { auth(); json(ArchivedRequest(archived)) } }
    }

    suspend fun deleteProduct(id: String) {
        call { delete(url("/api/v1/products/$id")) { auth() } }
    }

    suspend fun updateBarcode(productId: String, barcodeId: String, input: BarcodeInput) {
        call { put(url("/api/v1/products/$productId/barcodes/$barcodeId")) { auth(); json(input) } }
    }

    suspend fun deleteBarcode(productId: String, barcodeId: String) {
        call { delete(url("/api/v1/products/$productId/barcodes/$barcodeId")) { auth() } }
    }

    /** Cria ou substitui a conversão do produto para [unitId] (docs/catalogo.md, Conversões). */
    suspend fun putConversion(productId: String, unitId: String, input: ProductUnitInput) {
        call { put(url("/api/v1/products/$productId/units/$unitId")) { auth(); json(input) } }
    }

    suspend fun deleteConversion(productId: String, unitId: String) {
        call { delete(url("/api/v1/products/$productId/units/$unitId")) { auth() } }
    }

    suspend fun createUnit(input: UnitInput) {
        call { post(url("/api/v1/units")) { auth(); json(input) } }
    }

    suspend fun updateUnit(id: String, input: UnitInput) {
        call { put(url("/api/v1/units/$id")) { auth(); json(input) } }
    }

    suspend fun deleteUnit(id: String) {
        call { delete(url("/api/v1/units/$id")) { auth() } }
    }

    /** [path] é `/meal-slots`, `/locations` ou `/stores`; as categorias têm as suas. */
    suspend fun updateNamed(path: String, id: String, input: NamedItemInput) {
        call { put(url("/api/v1$path/$id")) { auth(); json(input) } }
    }

    suspend fun deleteNamed(path: String, id: String) {
        call { delete(url("/api/v1$path/$id")) { auth() } }
    }

    /** A sugestão do Open Food Facts para um código que a casa não conhece (docs/open-food-facts.md). */
    suspend fun offSuggestion(code: String): OffSuggestionDto =
        call { get(url("/api/v1/barcodes/${code.encodeURLPathPart()}/open-food-facts")) { auth() } }.body()

    suspend fun importOffImage(productId: String, barcodeId: String): ImageDto =
        call { post(url("/api/v1/products/$productId/barcodes/$barcodeId/image/open-food-facts")) { auth() } }.body()

    /** [path] é o do registo: `/products/{id}`, `/products/{id}/barcodes/{barcodeId}` ou `/recipes/{id}`. O corpo é o ficheiro. */
    suspend fun putImage(path: String, bytes: ByteArray): ImageDto = call {
        put(url("/api/v1$path/image")) {
            auth()
            // O servidor lê o tipo dos primeiros bytes (docs/imagens.md); as apps enviam JPEG.
            contentType(ContentType.Image.JPEG)
            setBody(bytes)
        }
    }.body()

    suspend fun deleteImage(path: String) {
        call { delete(url("/api/v1$path/image")) { auth() } }
    }

    /** Com [includeArchived], também as arquivadas: servem para dar nome às receitas do plano e do histórico. */
    suspend fun recipes(includeArchived: Boolean): List<RecipeSummaryDto> =
        call { get(url("/api/v1/recipes")) { auth(); parameter("includeArchived", includeArchived) } }.body()

    suspend fun recipe(id: String): RecipeDto = call { get(url("/api/v1/recipes/$id")) { auth() } }.body()

    suspend fun createRecipe(input: RecipeInput): RecipeDto = call { post(url("/api/v1/recipes")) { auth(); json(input) } }.body()

    /** Substitui a receita inteira, ingredientes incluídos (docs/receitas.md, Receitas e ingredientes). */
    suspend fun updateRecipe(id: String, input: RecipeInput): RecipeDto = call { put(url("/api/v1/recipes/$id")) { auth(); json(input) } }.body()

    suspend fun setRecipeArchived(id: String, archived: Boolean) {
        call { put(url("/api/v1/recipes/$id/archived")) { auth(); json(ArchivedRequest(archived)) } }
    }

    suspend fun deleteRecipe(id: String) {
        call { delete(url("/api/v1/recipes/$id")) { auth() } }
    }

    /** O que é preciso para [servings] porções e se o stock chega (docs/receitas.md, Disponibilidade). */
    suspend fun recipeAvailability(id: String, servings: String): RecipeAvailabilityDto =
        call { get(url("/api/v1/recipes/$id/availability")) { auth(); parameter("servings", servings) } }.body()

    suspend fun cook(id: String, input: CookInput): CookResultDto = call { post(url("/api/v1/recipes/$id/cook")) { auth(); json(input) } }.body()

    /** O plano resolvido de [from] a [to], inclusive (docs/plano.md, O plano de uma data). */
    suspend fun mealPlan(from: String, to: String): List<MealPlanCellDto> =
        call { get(url("/api/v1/meal-plan")) { auth(); parameter("from", from); parameter("to", to) } }.body()

    /** Muda uma refeição só numa data; sem entradas, fica saltada. */
    suspend fun putOverride(date: String, slotId: String, input: EntriesInput): MealPlanCellDto =
        call { put(url("/api/v1/meal-plan/$date/$slotId")) { auth(); json(input) } }.body()

    /** Apaga a alteração pontual: a refeição volta à rotação. */
    suspend fun deleteOverride(date: String, slotId: String) {
        call { delete(url("/api/v1/meal-plan/$date/$slotId")) { auth() } }
    }

    suspend fun rotations(): List<RotationSummaryDto> = call { get(url("/api/v1/meal-rotations")) { auth() } }.body()

    suspend fun rotation(id: String): RotationDto = call { get(url("/api/v1/meal-rotations/$id")) { auth() } }.body()

    suspend fun createRotation(input: RotationInput): RotationDto = call { post(url("/api/v1/meal-rotations")) { auth(); json(input) } }.body()

    suspend fun updateRotation(id: String, input: RotationInput): RotationDto =
        call { put(url("/api/v1/meal-rotations/$id")) { auth(); json(input) } }.body()

    suspend fun deleteRotation(id: String) {
        call { delete(url("/api/v1/meal-rotations/$id")) { auth() } }
    }

    /** Substitui as entradas de uma célula da rotação; [week] começa em 0 (a semana A) e [weekday] em 1 (segunda). */
    suspend fun putCell(rotationId: String, week: Int, weekday: Int, slotId: String, input: EntriesInput): RotationCellDto =
        call { put(url("/api/v1/meal-rotations/$rotationId/cells/$week/$weekday/$slotId")) { auth(); json(input) } }.body()

    /** "Atualizar com o que falta" (docs/lista-de-compras.md, O que falta). */
    suspend fun refresh(input: RefreshInput): RefreshResultDto = call { post(url("/api/v1/shopping-lists/refresh")) { auth(); json(input) } }.body()

    private fun HttpRequestBuilder.auth() {
        token()?.let { bearerAuth(it) }
    }

    private inline fun <reified T> HttpRequestBuilder.json(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    /**
     * Faz o pedido e traduz as falhas. Um 401 sem corpo é um token que já não vale; um 401 com corpo
     * é um erro da API, como uma password errada no login.
     */
    private suspend fun call(request: suspend HttpClient.() -> HttpResponse): HttpResponse {
        val response = try {
            http.request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw NetworkFailure(e)
        }
        if (response.status.isSuccess()) return response
        val error = runCatching { response.body<ApiError>() }.getOrNull()
        if (response.status == HttpStatusCode.Unauthorized && error == null) throw SessionExpired()
        throw ApiFailure(response.status.value, error?.code ?: "http_${response.status.value}", error?.message ?: response.status.description)
    }

    private fun url(path: String) = baseUrl + path
}
