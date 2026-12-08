package io.github.leand12.grocy.client

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.start.StartScreen
import io.github.leand12.grocy.client.start.StartViewModel
import io.github.leand12.grocy.client.start.Step
import io.github.leand12.grocy.client.ui.theme.GrocyTheme
import org.koin.compose.viewmodel.koinViewModel

/** A raiz, no Android e na web: a primeira utilização e a entrada até haver casa, e depois a app. */
@Composable
fun Root() {
    GrocyTheme {
        val start = koinViewModel<StartViewModel>()
        val state by start.state.collectAsStateWithLifecycle()
        if (state.step == Step.Done) App() else StartScreen(state, start)
    }
}
