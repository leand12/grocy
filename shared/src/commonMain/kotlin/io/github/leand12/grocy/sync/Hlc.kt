package io.github.leand12.grocy.sync

/**
 * Carimbo de um Hybrid Logical Clock: hora em ms, contador e nó (o id do token do dispositivo).
 * Ganha o maior; com a mesma hora, o maior contador; com os dois iguais, o maior nó.
 *
 * Em texto é "001764417600000:00003:<nó>". A hora e o contador têm largura fixa, por isso
 * comparar os textos dá a mesma ordem que comparar os carimbos, também numa consulta do Room.
 */
data class Hlc(val millis: Long, val counter: Int, val node: String) : Comparable<Hlc> {

    init {
        require(millis in 0..MAX_MILLIS) { "hora fora do intervalo: $millis" }
        require(counter in 0..MAX_COUNTER) { "contador fora do intervalo: $counter" }
        require(node.isNotEmpty() && ':' !in node) { "nó inválido: '$node'" }
    }

    // compareValuesBy compara pela primeira propriedade e só passa à seguinte se empatar.
    override fun compareTo(other: Hlc) = compareValuesBy(this, other, Hlc::millis, Hlc::counter, Hlc::node)

    override fun toString() = millis.toString().padStart(MILLIS_DIGITS, '0') + ":" + counter.toString().padStart(COUNTER_DIGITS, '0') + ":" + node

    companion object {
        private const val MILLIS_DIGITS = 15
        private const val COUNTER_DIGITS = 5
        private const val MAX_MILLIS = 999_999_999_999_999L
        private const val MAX_COUNTER = 99_999
        private val pattern = Regex("""^(\d{$MILLIS_DIGITS}):(\d{$COUNTER_DIGITS}):([^:]+)$""")

        /** Lê o texto de [toString]; lança IllegalArgumentException se não for um carimbo. */
        fun parse(text: String): Hlc {
            val (millis, counter, node) = pattern.matchEntire(text)?.destructured
                ?: throw IllegalArgumentException("Carimbo inválido: '$text'")
            return Hlc(millis.toLong(), counter.toInt(), node)
        }

        /**
         * O carimbo de uma alteração nova em [node], à hora [nowMillis], depois de já ter visto [latest].
         * Usa a maior das duas horas; se o relógio estiver atrasado, fica com a hora vista e soma 1 ao
         * contador. Assim, uma alteração feita depois de ver outra ganha-lhe sempre.
         */
        fun next(latest: Hlc?, nowMillis: Long, node: String): Hlc = when {
            latest == null || nowMillis > latest.millis -> Hlc(nowMillis, 0, node)
            latest.counter < MAX_COUNTER -> Hlc(latest.millis, latest.counter + 1, node)
            else -> Hlc(latest.millis + 1, 0, node)
        }
    }
}

/**
 * O relógio de um dispositivo: dá a cada alteração um carimbo maior do que tudo o que já viu,
 * incluindo os carimbos recebidos dos outros ([observe]). Não é seguro entre threads.
 */
class HlcClock(private val node: String, private val now: () -> Long) {
    private var latest: Hlc? = null

    /** O carimbo de uma alteração feita agora neste dispositivo. */
    fun tick(): Hlc = Hlc.next(latest, now(), node).also { latest = it }

    /** Regista um carimbo vindo de outro dispositivo, por exemplo no field_clock de um item recebido. */
    fun observe(remote: Hlc) {
        if (latest.let { it == null || remote > it }) latest = remote
    }
}
