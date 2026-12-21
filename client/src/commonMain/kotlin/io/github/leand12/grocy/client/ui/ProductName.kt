package io.github.leand12.grocy.client.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.product_family_crumb
import org.jetbrains.compose.resources.stringResource

/**
 * O nome do pai de uma variedade, que lhe dá o contexto: sozinha, "Natural" não diz de quê. Null fora de uma família,
 * e também quando a variedade já tem o nome dele ("Leite meio-gordo" em "Leite").
 */
fun House.familyName(product: ProductDto?): String? {
    val parent = product?.parentId?.let { products[it] } ?: return null
    return parent.name.takeUnless { product.name.startsWith(it, ignoreCase = true) }
}

/** O nome de uma variedade numa frase, com o da família: "Iogurte natural", "Leite meio-gordo". */
fun spokenName(name: String, family: String?): String =
    if (family == null) name else "$family ${name.replaceFirstChar { it.lowercase() }}"

/**
 * O nome de um produto numa linha ou num título (docs/fluxos.md, Regras comuns). Numa variedade, o da família vem
 * antes, a cinzento, como no título da ficha: "Iogurte › Natural".
 */
@Composable
fun ProductName(
    name: String,
    family: String?,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textDecoration: TextDecoration? = null,
) {
    if (family == null) {
        Text(name, modifier, color = color, style = style, textDecoration = textDecoration)
        return
    }
    val crumb = stringResource(Res.string.product_family_crumb, family)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = muted)) { append(crumb) }
        append(" ")
        append(name)
    }
    Text(text, modifier, color = color, style = style, textDecoration = textDecoration)
}

/** O nome de [product] com o da família, nas listas que escolhem um produto: procurar "natural" não diz de quê. */
@Composable
fun ProductName(product: ProductDto, house: House?, modifier: Modifier = Modifier) {
    ProductName(product.name, house?.familyName(product), modifier)
}
