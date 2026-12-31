package io.github.leand12.grocy.client.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import io.github.leand12.grocy.client.data.CodeShape
import io.github.leand12.grocy.client.data.SeenCode
import io.github.leand12.grocy.client.data.pickCode
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.scan_permission
import io.github.leand12.grocy.client.resources.scan_permission_button
import org.jetbrains.compose.resources.stringResource

actual val canScanBarcodes: Boolean = true

/**
 * O CameraX com o leitor do ML Kit, com o modelo incluído na app: lê sem rede e sem os serviços do
 * Google Play. Lê as barras das embalagens, os QR codes e os Data Matrix; o [pickCode] escolhe o
 * código de cada imagem, para um QR code de publicidade não passar pelo código de um produto.
 */
@Composable
actual fun CameraScanner(onCode: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        Column(modifier.padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.scan_permission), textAlign = TextAlign.Center)
            Button({ permission.launch(Manifest.permission.CAMERA) }, Modifier.padding(top = 16.dp)) {
                Text(stringResource(Res.string.scan_permission_button))
            }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCode by rememberUpdatedState(onCode)
    val controller = remember {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
                    Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_ITF,
                    Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX,
                )
                .build(),
        )
        val executor = ContextCompat.getMainExecutor(context)
        LifecycleCameraController(context).apply {
            setImageAnalysisAnalyzer(
                executor,
                MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, executor) { result ->
                    val seen = result.getValue(scanner).orEmpty().mapNotNull { barcode ->
                        val shape = when (barcode.format) {
                            Barcode.FORMAT_QR_CODE -> CodeShape.Qr
                            Barcode.FORMAT_DATA_MATRIX -> CodeShape.DataMatrix
                            else -> CodeShape.Linear
                        }
                        barcode.rawValue?.let { SeenCode(shape, it) }
                    }
                    pickCode(seen)?.let { currentOnCode(it) }
                },
            )
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    AndroidView(factory = { PreviewView(it).apply { this.controller = controller } }, modifier = modifier)
}
