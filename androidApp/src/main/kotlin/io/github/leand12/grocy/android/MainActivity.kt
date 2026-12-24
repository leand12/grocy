package io.github.leand12.grocy.android

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.leand12.grocy.client.Root
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }

    /**
     * A app é só em pt-PT (docs/clientes.md, Língua), mas o Material (o calendário, o relógio, os nomes dos meses)
     * segue a língua do sistema, e num telemóvel em inglês ficava em inglês. O ecrã usa uma configuração em pt-PT, com a
     * semana a começar à segunda (`fw-mon`), como no Plano: o CLDR põe Portugal ao domingo.
     */
    override fun attachBaseContext(newBase: Context) {
        Locale.setDefault(PORTUGUESE)
        val configuration = Configuration(newBase.resources.configuration).apply { setLocale(PORTUGUESE) }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    private companion object {
        val PORTUGUESE: Locale = Locale.forLanguageTag("pt-PT-u-fw-mon")
    }
}
