package com.rst.multiagent.specialist

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Base64

/** Draws a text as QR code, as SVG in a `data:` URL: it needs no server and stays sharp. */
internal object QrCode {

    /** The light border in modules that scanners need. */
    private const val MARGIN = 4
    private const val PIXELS_PER_MODULE = 5

    private val HINTS = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to MARGIN,
    )

    fun dataUrl(text: String): String =
        "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg(text).toByteArray())

    /** One unit for each module; the white ground keeps it readable in a dark host. */
    fun svg(text: String): String {
        // Size 0 asks for the smallest matrix: one point for each module
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, HINTS)
        val path = buildString {
            for (y in 0 until matrix.height) {
                var x = 0
                while (x < matrix.width) {
                    val start = x
                    while (x < matrix.width && matrix.get(x, y)) x++
                    if (x > start) append("M$start ${y}h${x - start}v1h-${x - start}z") else x++
                }
            }
        }
        val pixels = matrix.width * PIXELS_PER_MODULE
        return """<svg xmlns="http://www.w3.org/2000/svg" width="$pixels" height="$pixels" viewBox="0 0 ${matrix.width} ${matrix.height}" shape-rendering="crispEdges">""" +
            """<path fill="#fff" d="M0 0h${matrix.width}v${matrix.height}H0z"/><path d="$path"/></svg>"""
    }
}
