package io.github.leand12.grocy.client.stock

import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.BatchKind
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.baseAmount
import io.github.leand12.grocy.client.data.byPresence
import io.github.leand12.grocy.client.data.isFrozen
import io.github.leand12.grocy.client.data.summary
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.a_recipe
import io.github.leand12.grocy.client.resources.did_adjust
import io.github.leand12.grocy.client.resources.did_consume
import io.github.leand12.grocy.client.resources.did_cook
import io.github.leand12.grocy.client.resources.did_finish
import io.github.leand12.grocy.client.resources.did_open
import io.github.leand12.grocy.client.resources.did_open_used
import io.github.leand12.grocy.client.resources.did_purchase
import io.github.leand12.grocy.client.resources.did_put_away
import io.github.leand12.grocy.client.resources.did_spoil
import io.github.leand12.grocy.client.resources.did_transfer_ambient
import io.github.leand12.grocy.client.resources.did_transfer_freezer
import io.github.leand12.grocy.client.resources.did_transfer_fridge
import io.github.leand12.grocy.client.resources.other_did_adjust
import io.github.leand12.grocy.client.resources.other_did_consume
import io.github.leand12.grocy.client.resources.other_did_cook
import io.github.leand12.grocy.client.resources.other_did_open
import io.github.leand12.grocy.client.resources.other_did_open_used
import io.github.leand12.grocy.client.resources.other_did_purchase
import io.github.leand12.grocy.client.resources.other_did_spoil
import io.github.leand12.grocy.client.resources.other_did_transfer_ambient
import io.github.leand12.grocy.client.resources.other_did_transfer_freezer
import io.github.leand12.grocy.client.resources.other_did_transfer_fridge
import io.github.leand12.grocy.client.resources.someone
import io.github.leand12.grocy.client.resources.stock_amount_of
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.label
import io.github.leand12.grocy.client.ui.spokenName
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.math.abs

/**
 * O que um batch fez, numa frase: "Gastaste 1 L de leite meio-gordo", ou "Ana abriu 1 L de leite
 * meio-gordo" se foi outra pessoa. É uma função suspensa porque os avisos se montam numa corrotina.
 * [recipes] dá o nome às receitas cozinhadas, que não ficam no telemóvel.
 */
suspend fun describe(batch: BatchDto, house: House, me: String?, recipes: Map<String, String> = emptyMap()): String {
    val summary = batch.summary()
    if (summary.kind == BatchKind.Purchase && summary.productIds.size > 1) {
        return getPluralString(Res.plurals.did_put_away, summary.productIds.size, summary.productIds.size)
    }
    val product = summary.productId?.let { house.products[it] }
    // O nome a meio da frase, com o da família numa variedade: "1 L de leite meio-gordo".
    val name = product?.let { spokenName(it.name, house.familyName(it)) }?.replaceFirstChar { it.lowercase() }.orEmpty()
    // Tirado do Congelador (ou comprado para lá), diz-se na unidade base, como esses lotes se mostram.
    val frozen = summary.lotIds.isNotEmpty() && summary.lotIds.all { id -> (batch.lots.firstOrNull { it.id == id } ?: house.lots[id])?.isFrozen == true }
    val amount = summary.amount?.let { change ->
        product?.let { if (frozen) house.baseAmount(it, Quantity(abs(change.milli))) else house.amount(it, Quantity(abs(change.milli))) }
    }
    val subject = when {
        summary.kind == BatchKind.Cook -> summary.recipeId?.let { recipes[it] } ?: getString(Res.string.a_recipe)
        amount == null -> name
        summary.kind == BatchKind.Adjust -> "$name (${if (summary.amount!! < Quantity.ZERO) "−" else "+"}${amount.label()})"
        else -> getString(Res.string.stock_amount_of, amount.label(), name)
    }
    // Acabar um produto por presença é igual para todos.
    if (summary.kind == BatchKind.Consume && product?.byPresence == true) return getString(Res.string.did_finish, name)

    // Abrir e gastar logo parte do aberto (a cebola cortada): "Abriste 1 un de cebola e gastaste 75 g".
    val used = summary.used?.takeIf { summary.kind == BatchKind.Open && it > Quantity.ZERO }?.let { qty ->
        product?.let { if (frozen) house.baseAmount(it, qty) else house.amount(it, qty) }?.label()
    }
    if (used != null) {
        if (batch.userId != null && batch.userId == me) return getString(Res.string.did_open_used, subject, used)
        val who = batch.userId?.let { house.users[it]?.displayName } ?: getString(Res.string.someone)
        return getString(Res.string.other_did_open_used, who, subject, used)
    }

    val (mine, theirs) = if (summary.kind == BatchKind.Transfer) moves.getValue(summary.storage ?: Storage.AMBIENT) else phrases.getValue(summary.kind)
    if (batch.userId != null && batch.userId == me) return getString(mine, subject)
    val who = batch.userId?.let { house.users[it]?.displayName } ?: getString(Res.string.someone)
    return getString(theirs, who, subject)
}

/** Por operação: a frase de quem a fez neste dispositivo, e a de outra pessoa. Mudar de sítio está em [moves]. */
private val phrases: Map<BatchKind, Pair<StringResource, StringResource>> = mapOf(
    BatchKind.Purchase to (Res.string.did_purchase to Res.string.other_did_purchase),
    BatchKind.Consume to (Res.string.did_consume to Res.string.other_did_consume),
    BatchKind.Spoil to (Res.string.did_spoil to Res.string.other_did_spoil),
    BatchKind.Open to (Res.string.did_open to Res.string.other_did_open),
    BatchKind.Adjust to (Res.string.did_adjust to Res.string.other_did_adjust),
    BatchKind.Cook to (Res.string.did_cook to Res.string.other_did_cook),
)

/**
 * Mudar de sítio, pelo destino. Os sítios são fixos, por isso cada frase leva o artigo ("para o Frigorífico"); congelar e
 * descongelar dizem-se igual, como o botão "Mudar de sítio".
 */
private val moves: Map<String, Pair<StringResource, StringResource>> = mapOf(
    Storage.AMBIENT to (Res.string.did_transfer_ambient to Res.string.other_did_transfer_ambient),
    Storage.FRIDGE to (Res.string.did_transfer_fridge to Res.string.other_did_transfer_fridge),
    Storage.FREEZER to (Res.string.did_transfer_freezer to Res.string.other_did_transfer_freezer),
)
