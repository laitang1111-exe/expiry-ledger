package com.lidesheng.expiryledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

/**
 * 把批次的条码画成可以被扫描枪/手机扫的条码（Code 128）。
 * 画不出来（空码、非 ASCII）时返回 null，由调用方显示文字提示。
 */
@Composable
fun BarcodeView(
    code: String,
    modifier: Modifier = Modifier,
    heightDp: Int = 140,
) {
    val matrix: BitMatrix? = remember(code) {
        if (code.isBlank()) return@remember null
        val candidates = when {
            code.matches(Regex("^\\d{13}$")) -> listOf(BarcodeFormat.EAN_13, BarcodeFormat.CODE_128)
            code.matches(Regex("^\\d{12}$")) -> listOf(BarcodeFormat.UPC_A, BarcodeFormat.CODE_128)
            code.matches(Regex("^\\d{8}$")) -> listOf(BarcodeFormat.EAN_8, BarcodeFormat.CODE_128)
            else -> listOf(BarcodeFormat.CODE_128)
        }
        for (fmt in candidates) {
            try {
                return@remember MultiFormatWriter().encode(
                    code,
                    fmt,
                    900,
                    300,
                    mapOf(com.google.zxing.EncodeHintType.MARGIN to 12)
                )
            } catch (_: Exception) {
                // 换下一个格式
            }
        }
        null
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(Color.White)
    ) {
        val m = matrix ?: return@Canvas
        val module = size.width / m.width
        for (x in 0 until m.width) {
            if (m.get(x, m.height / 2)) {
                drawRect(
                    color = Color.Black,
                    topLeft = androidx.compose.ui.geometry.Offset(x * module, 0f),
                    size = androidx.compose.ui.geometry.Size(module + 0.6f, size.height)
                )
            }
        }
    }
}
