package com.expeysi.app.ui.common

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** Чёрно-белый QR-битмап по payload; сбой кодирования даёт null. */
fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(
        payload,
        BarcodeFormat.QR_CODE,
        sizePx,
        sizePx,
        // Белая рамка вокруг QR в два модуля — тихая зона для считывания.
        mapOf(EncodeHintType.MARGIN to 2),
    )
    val pixels = IntArray(sizePx * sizePx) { index ->
        if (matrix[index % sizePx, index / sizePx]) MODULE else BACKGROUND
    }
    Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
}.getOrNull()

private const val MODULE = 0xFF000000.toInt()
private const val BACKGROUND = 0xFFFFFFFF.toInt()
