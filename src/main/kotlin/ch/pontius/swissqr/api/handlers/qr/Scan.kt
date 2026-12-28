package ch.pontius.swissqr.api.handlers.qr

import boofcv.factory.fiducial.FactoryFiducial
import boofcv.io.image.ConvertBufferedImage
import boofcv.struct.image.GrayU8
import ch.pontius.swissqr.api.handlers.API_KEY_HEADER
import ch.pontius.swissqr.api.model.service.bill.Bill
import ch.pontius.swissqr.api.model.service.status.ErrorStatus
import ch.pontius.swissqr.api.model.service.status.ErrorStatusException
import io.javalin.http.Context
import io.javalin.openapi.*
import net.codecrete.qrbill.generator.QRBill
import net.codecrete.qrbill.generator.QRBillValidationError
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.math.min
import kotlin.math.sqrt

/** Maximum size of an uploaded file in bytes. */
private const val MAX_UPLOAD_SIZE = 10 * 1024 * 1024

/** Maximum number of pages of a PDF document that are scanned. */
private const val MAX_PDF_PAGES = 20

/** Maximum number of pixels of a single image (or rendered PDF page) that is scanned. */
private const val MAX_PIXELS = 25_000_000L

/** Resolution used to render the pages of a PDF document. */
private const val PDF_DPI = 300.0f

/**
 *
 * @author Ralph Gasser
 * @version 1.0
 */
@OpenApi(
    summary = "Scans a swiss QR code with the given information and returns the data it contains.",
    path = "/api/qr/scan",
    methods = [HttpMethod.POST],
    headers = [
        OpenApiParam(API_KEY_HEADER, String::class, description = "API Token used for authentication. Syntax: Bearer <Token>", required = true)
    ],
    requestBody = OpenApiRequestBody(content = [
        OpenApiContent(from = ByteArray::class, type = "image/png"),
        OpenApiContent(from = ByteArray::class, type = "image/jpg"),
        OpenApiContent(from = ByteArray::class, type = "application/pdf"),
        OpenApiContent(from = ByteArray::class, type = "application/octet-stream")
    ]),
    security = [OpenApiSecurity("bearerAuth")],
    tags = ["QR Scanner"],
    responses = [
        OpenApiResponse("200", [OpenApiContent(Array<Bill>::class)]),
        OpenApiResponse("400", [OpenApiContent(ErrorStatus::class)]),
        OpenApiResponse("401", [OpenApiContent(ErrorStatus::class)]),
        OpenApiResponse("404", [OpenApiContent(ErrorStatus::class)]),
        OpenApiResponse("413", [OpenApiContent(ErrorStatus::class)])
    ]
)
fun scanQRCode(ctx: Context) {
    /* Scan images one by one and collect the content of all QR codes found (the detector re-uses its detections). */
    val detector = FactoryFiducial.qrcode(null, GrayU8::class.java)
    val messages = mutableListOf<String>()
    forEachImage(ctx) { img ->
        val gray8 = ConvertBufferedImage.convertFrom(img, null as GrayU8?)
        detector.process(gray8)
        detector.detections.mapNotNullTo(messages) { it.message }
    }

    /* Decode QR codes; everything that is not a (supported) Swiss QR code is skipped. */
    val bills = messages.mapNotNull {
        try {
            Bill(QRBill.decodeQrCodeText(it))
        } catch (_: QRBillValidationError) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }.toTypedArray()

    /* Report error if no result could be found. */
    if (bills.isEmpty()) {
        throw ErrorStatusException(404, "Provided data did not contain any Swiss QR code.")
    }

    /* Write results to stream. */
    ctx.res().contentType = "application/json"
    ctx.json(bills)
}

/**
 * Extracts the images contained in the given [Context]'s HTTP request and hands them to the provided [action] one by one.
 *
 * @param ctx The [Context] to extract the images from.
 * @param action The action to perform for every image.
 */
private fun forEachImage(ctx: Context, action: (BufferedImage) -> Unit) {
    when (ctx.contentType()?.substringBefore(';')?.trim()?.lowercase()) {
        "image/jpeg",
        "image/jpg",
        "image/png" -> action(readImage(readBody(ctx)))
        "application/pdf" -> forEachPage(readBody(ctx), action)
        "application/octet-stream" -> {
            val bytes = readBody(ctx)
            if (isPdf(bytes)) forEachPage(bytes, action) else action(readImage(bytes))
        }
        else -> throw ErrorStatusException(400, "Provided content type '${ctx.contentType()}' is not supported!")
    }
}

/**
 * Reads the body of the given [Context]'s HTTP request, enforcing the [MAX_UPLOAD_SIZE].
 *
 * @param ctx The [Context] to read the body from.
 * @return The body as [ByteArray]
 */
private fun readBody(ctx: Context): ByteArray {
    if (ctx.req().contentLengthLong > MAX_UPLOAD_SIZE) {
        throw ErrorStatusException(413, "Provided file is too large. The maximum size is ${MAX_UPLOAD_SIZE / (1024 * 1024)} MB.")
    }
    val bytes = ctx.req().inputStream.readNBytes(MAX_UPLOAD_SIZE + 1)
    if (bytes.size > MAX_UPLOAD_SIZE) {
        throw ErrorStatusException(413, "Provided file is too large. The maximum size is ${MAX_UPLOAD_SIZE / (1024 * 1024)} MB.")
    }
    return bytes
}

/**
 * Checks if the given [ByteArray] starts with the signature of a PDF document.
 */
private fun isPdf(bytes: ByteArray): Boolean
    = bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte()

/**
 * Decodes the given [ByteArray] into a [BufferedImage]. The size of the image is checked before it is decoded.
 *
 * @param bytes The [ByteArray] to decode.
 * @return The decoded [BufferedImage]
 */
private fun readImage(bytes: ByteArray): BufferedImage {
    val image = try {
        ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { stream ->
            val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return@use null
            try {
                reader.input = stream
                if (reader.getWidth(0).toLong() * reader.getHeight(0).toLong() > MAX_PIXELS) {
                    throw ErrorStatusException(400, "Provided image is too large. The maximum size is ${MAX_PIXELS / 1_000_000} megapixels.")
                }
                reader.read(0)
            } finally {
                reader.dispose()
            }
        }
    } catch (_: IOException) {
        null
    }
    return image ?: throw ErrorStatusException(400, "Provided data could not be read as an image.")
}

/**
 * Renders the pages of the given PDF document and hands them to the provided [action] one by one.
 *
 * @param bytes The [ByteArray] containing the PDF document.
 * @param action The action to perform for every rendered page.
 */
private fun forEachPage(bytes: ByteArray, action: (BufferedImage) -> Unit) {
    try {
        Loader.loadPDF(bytes).use { doc ->
            if (doc.numberOfPages > MAX_PDF_PAGES) {
                throw ErrorStatusException(400, "Provided PDF document has too many pages. The maximum is $MAX_PDF_PAGES pages.")
            }
            val renderer = PDFRenderer(doc)
            for (index in 0 until doc.numberOfPages) {
                /* Lower the resolution for oversized pages, so that the rendered image does not exceed MAX_PIXELS. */
                val box = doc.getPage(index).cropBox
                val scale = min(PDF_DPI / 72.0f, sqrt(MAX_PIXELS / (box.width * box.height)))
                action(renderer.renderImage(index, scale, ImageType.RGB))
            }
        }
    } catch (_: IOException) {
        throw ErrorStatusException(400, "Failed to read provided PDF document.")
    }
}
