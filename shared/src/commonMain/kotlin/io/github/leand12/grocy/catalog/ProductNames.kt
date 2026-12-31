package io.github.leand12.grocy.catalog

/**
 * O nome de uma variedade numa frase, com o da família antes: "Iogurte natural", "Licor café". É também o nome com que
 * fica ao sair da família (docs/catalogo.md, Variedades). Fora de uma família, [family] é null. Uma sigla ("UHT")
 * fica como está.
 */
fun spokenName(name: String, family: String?): String = when {
    family == null -> name
    name.getOrNull(1)?.isUpperCase() == true -> "$family $name"
    else -> "$family ${name.replaceFirstChar { it.lowercase() }}"
}

/**
 * O nome que o formulário propõe a um produto que muda de família, de [from] para [to] (null fora de uma). Uma variedade
 * tem só o que a distingue, porque se mostra sempre com a família antes:
 * - ao entrar, perde o nome da família no início: "Arroz agulha" em "Arroz" fica "Agulha";
 * - ao sair, ganha-o, como em [spokenName]: "Café" em "Licor" fica "Licor café";
 * - de uma família para outra, fica como está.
 */
fun nameForFamily(name: String, from: String?, to: String?): String {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() || from != null && to != null -> name
        to == null -> if (from == null) name else spokenName(trimmed, from)
        !trimmed.startsWith("$to ", ignoreCase = true) -> name
        else -> trimmed.substring(to.length + 1).trim().replaceFirstChar { it.uppercase() }
    }
}
