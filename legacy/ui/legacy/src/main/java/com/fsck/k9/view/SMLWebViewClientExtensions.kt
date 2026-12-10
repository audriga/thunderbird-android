package com.fsck.k9.view

//import net.thunderbird.core.preference.GeneralSettings
//import net.thunderbird.core.preference.PreferenceManager
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.Browser
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.Toast
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import app.k9mail.legacy.di.DI
import app.k9mail.legacy.message.controller.MessageReference
import com.audriga.h2lj.model.StructuredSyntax
import com.audriga.h2lj.parser.StructuredDataExtractionUtils
import com.fsck.k9.CoreResourceProvider
import com.fsck.k9.activity.MessageCompose
import com.fsck.k9.activity.compose.SMLMessageComposeUtil
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.helper.ClipboardManager
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.internet.Headers.contentType
import com.fsck.k9.mail.internet.MimeBodyPart
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeParameterEncoder
import com.fsck.k9.mail.internet.TextBody
import com.fsck.k9.message.MessageBuilder.Callback
import com.fsck.k9.message.SimpleMessageFormat
import com.fsck.k9.message.SimpleSmlMessageBuilder
import com.fsck.k9.message.SmlMessageUtil
import com.fsck.k9.provider.AttachmentTempFileProvider
import com.fsck.k9.sml.SMLUtil
import com.fsck.k9.sml.SMLUtil.getButtons
import com.fsck.k9.ui.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import java.io.File
import java.net.URI
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException
import java.util.Date
import java.util.Locale
import net.fortuna.ical4j.data.CalendarBuilder
import net.fortuna.ical4j.model.Calendar
import net.fortuna.ical4j.model.ComponentContainer
import net.fortuna.ical4j.model.Parameter
import net.fortuna.ical4j.model.Property
import net.fortuna.ical4j.model.PropertyContainer
import net.fortuna.ical4j.model.component.CalendarComponent
import net.fortuna.ical4j.model.component.VEvent
import net.fortuna.ical4j.model.parameter.Cn
import net.fortuna.ical4j.model.parameter.PartStat
import net.fortuna.ical4j.model.parameter.Rsvp
import net.fortuna.ical4j.model.property.Attendee
import net.fortuna.ical4j.model.property.Description
import net.fortuna.ical4j.model.property.DtEnd
import net.fortuna.ical4j.model.property.DtStamp
import net.fortuna.ical4j.model.property.DtStart
import net.fortuna.ical4j.model.property.LastModified
import net.fortuna.ical4j.model.property.Location
import net.fortuna.ical4j.model.property.Method
import net.fortuna.ical4j.model.property.Organizer
import net.fortuna.ical4j.model.property.ProdId
import net.fortuna.ical4j.model.property.Summary
import net.fortuna.ical4j.model.property.Uid
import net.fortuna.ical4j.model.property.Url
import net.fortuna.ical4j.util.Uris
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountId
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Request.Builder
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.encodeUtf8
import org.audriga.ld2h.JsonLdDeserializer
import org.audriga.ld2h.MustacheRenderer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val TAG = "SMLWebViewClientExtensions"

class SMLWebViewClientExtensions(
    private val clipboardManager: ClipboardManager,
    private val messageReference: MessageReference?,
    private val webViewClient: WebViewClient,
) : KoinComponent {
    private val logger: Logger by inject()
//    private val preferenceManager: PreferenceManager<GeneralSettings> by inject()
    private val generalSettingsManager: GeneralSettingsManager by inject()

    fun shouldOverrideUrlLoading(webView: WebView, uri: Uri): Boolean {
        return when (uri.scheme) {
            XSTORY_SCHEME -> {
                xstory(webView.context, uri)
                true
            }

            XRELOAD_SCHEME -> {
                xreload(webView.context, uri)
                true
            }

            XCLIPBOARD_SCHEME -> {
                copyToClipboard(uri)
                true
            }

            MAILTO_SCHEME -> {
                mailTo(webView.context, uri)
                true
            }

            XREQUEST_SCHEME -> {
                xrequest(uri, logger)
                true
            }

            XPOPUPCARD_SCHEMA -> {
                xpopupcard(webView.context, uri)
                true
            }

            XLOADCARDS_SCHEME -> {
                xloadcards(webView.context, uri)
                true
            }

            XSHARE_AS_FILE_SCHEME -> {
                xshareAsFile(webView.context, uri, logger)
                true
            }

            XSHARE_AS_CALENDAR_SCHEME -> {
                xshareAsCal(webView.context, uri, logger)
                true
            }

            XSHARE_AS_MAIL -> {
                xshareAsMail(webView.context, uri)
                true
            }

            XBARCODE -> {
                openBarcode(webView.context, uri)
                true
            }

            XSHOW_SOURCE -> {
                xShowSource(webView.context, uri)
                true
            }

            XIMIP -> {
                xIMIP(webView.context, uri)
                true
            }

            XPLAY_MEDIA -> {
                xPlayMedia(webView.context, uri)
                true
            }

            XSUBMIT -> {
                xSubmit(webView.context, uri)
                true
            }

            else -> {
                // openUrl will be called from K9WebViewClient already.
                false
            }
        }
    }

    private fun copyToClipboard(uri: Uri) {
        val content = uri.schemeSpecificPart
        val label = "Copied $content"
        clipboardManager.setText(label, content)
    }

    private fun xIMIP(context: Context, uri: Uri) {
        val base64 = uri.authority
        val data: ByteArray = Base64.decode(base64, Base64.NO_WRAP + Base64.URL_SAFE)
        val text = String(data, charset("UTF-8"))
        val json = JSONObject(text)
        val query = uri.query
        val action = when {
            query.equals("accept") -> {
                IMIPAction.Accept
            }

            query.equals("decline") -> {
                IMIPAction.Decline
            }

            query.equals("tentative") -> {
                IMIPAction.Tentative
            }

            else -> {
                null
            }
        }
        imipInteract(json, action, messageReference, generalSettingsManager, context, logger)
    }


    private fun xShowSource(context: Context, uri: Uri) {
        val encodedJsons = uri.schemeSpecificPart.split(",")
        val jsons = encodedJsons.map { String(Base64.decode(it, Base64.NO_WRAP + Base64.URL_SAFE)) }
        val json = jsons[0]
        showSource(context, webViewClient, clipboardManager, json)
    }

    private fun xshareAsMail(context: Context, uri: Uri) {
        val base64 = uri.authority
        val data: ByteArray = Base64.decode(base64, Base64.NO_WRAP + Base64.URL_SAFE)
        val text = String(data)
        shareAsSmlMail(context, messageReference, text)
    }


    @SuppressLint("SetJavaScriptEnabled")
    private fun showRenderedCardsPopup(
        context: Context,
        renderedDisplayHTMLs: List<String>,
    ) {
        showRenderedCardsPopup(context, renderedDisplayHTMLs, webViewClient)
    }


    private fun xpopupcard(context: Context, uri: Uri) {
        popupcard(context, uri, webViewClient, logger)
    }

    private fun xloadcards(context: Context, uri: Uri) {
        val encodedUrls = uri.schemeSpecificPart.split(",")
        val urls = encodedUrls.map { String(Base64.decode(it, Base64.NO_WRAP + Base64.URL_SAFE)) }
        downloadCards(context, urls, webViewClient, logger = logger)
    }


    private fun xreload(context: Context, uri: Uri) {
        val httpUri = uri.buildUpon().scheme("https").build()
        val (jsonSrc: String?, okErr: String?) = downloadPage(httpUri, logger = logger)


        val jsonLds: List<JSONObject>
        if (jsonSrc != null) {
            try {
                jsonLds = JsonLdDeserializer.deserialize(jsonSrc)
            } catch (e: JSONException) {
                logger.error(TAG, throwable = e, message = { "Error parsing reload response"})
                showToast(context, "Could not parse response")
                return
            }
            val renderer = MustacheRenderer()

            val renderedHTMLs: ArrayList<String> = ArrayList(jsonLds.size)
            for (jsonObject in jsonLds) {
                val buttons = getButtons(jsonObject)
                val result: String = renderer.render(jsonObject, buttons)
                renderedHTMLs.add(result)
            }


            showRenderedCardsPopup(context, renderedHTMLs)
        } else {
            showToast(context, "Got no content ($okErr)")
        }
    }
    private fun xSubmit(context: Context, uri: Uri) {

        // todo what to do when the user selects no votes?
        val uriParts = uri.schemeSpecificPart.split("?action=")
        val encodedTarget = uriParts.first()
        val queryParams = uriParts.last().split("&vote=")
        val action = queryParams.first()
        val votes = if (queryParams.size > 1) queryParams.last() else null
        val target = Uri.decode(encodedTarget)
        val actionOption = if (votes?.startsWith('[') ?: false) JSONArray(votes) else votes
        val actionData = createPollActionData(context, action, actionOption, messageReference) ?: return
        val (jsonSrc: String?, okErr: String?) = sendDataRequest(
            actionData,
            target,
            if (action == "close") "PUT" else "PATCH",
            logger,
        )

        val jsonLds: List<JSONObject>
        if (jsonSrc != null) {
            try {
                jsonLds = JsonLdDeserializer.deserialize(jsonSrc)
            } catch (e: JSONException) {
                logger.error(TAG, throwable = e, message = { "Error parsing patch response"})
                showToast(context, "Could not parse response")
                return
            }
            val renderer = MustacheRenderer()

            val renderedHTMLs: ArrayList<String> = ArrayList(jsonLds.size)
            for (jsonObject in jsonLds) {
                val buttons = getButtons(jsonObject)
                val result: String = renderer.render(jsonObject, buttons)
                renderedHTMLs.add(result)
            }


            showRenderedCardsPopup(context, renderedHTMLs)
        } else {
            showToast(context, "Got no content ($okErr)")
        }
    }



    @SuppressLint("SetJavaScriptEnabled")
    private fun xstory(context: Context, uri: Uri) {

        // https://www.geeksforgeeks.org/android-webview-in-kotlin/
        // https://stackoverflow.com/questions/5448841/what-do-setusewideviewport-and-setloadwithoverviewmode-precisely-do

        // https://stackoverflow.com/questions/47872078/how-to-load-an-url-inside-a-webview-using-android-kotlin
        // https://stackoverflow.com/questions/20333047/checking-internet-connection-in-webview

        val xwebView = WebView(context) // findViewById(R.id.webview)

//        xwebView.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
//        xwebView.forceLayout()
//        xwebView.settings.javaScriptEnabled = true
//        xwebView.settings.mediaPlaybackRequiresUserGesture = false
//        xwebView.settings.useWideViewPort = true
//        xwebView.settings.loadWithOverviewMode = true
//        xwebView.settings.javaScriptCanOpenWindowsAutomatically = true;
//        xwebView.settings.setSupportMultipleWindows(true)
//        xwebView.layout(0,0,-1,-1)
//        xwebView.layoutMode = -1
        xwebView.setBackgroundColor(Color.RED)
        xwebView.visibility = View.VISIBLE
        xwebView.webViewClient = object : WebViewClient() {
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                view?.loadUrl("" + url)
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                showToast(context, "load: $url")
                super.onPageStarted(view, url, favicon)
            }

            // https://stackoverflow.com/questions/18282892/android-webview-onpagefinished-called-twice
            //

            override fun onPageFinished(view: WebView?, url: String?) {
                showToast(
                    context,
                    "done: " + view?.progress + " / " + view?.contentHeight
                        + " / " + view?.title + " / " + url,
                )
                super.onPageFinished(view, url)
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                response: WebResourceResponse,
            ) {
                val errorMessage = "got HTTP Error!"
                showToast(context, errorMessage)
                super.onReceivedHttpError(view, request, response)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                val errorMessage = "got Error! $error"
                showToast(context, errorMessage)
                super.onReceivedError(view, request, error)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {

                val errorMessage = "onRenderProcessGone"
                showToast(context, errorMessage)

                return super.onRenderProcessGone(view, detail)
            }

            @SuppressLint("ThreadConstraint")
            override fun shouldOverrideUrlLoading(webView: WebView, request: WebResourceRequest): Boolean {

                val errorMessage = "onOverride " + request.url
                showToast(context, errorMessage)
                return shouldOverrideUrlLoading(webView, request.url)
            }

            // https://stackoverflow.com/questions/8200945/how-to-get-html-content-from-a-webview

        }
        xwebView.settings.javaScriptEnabled = true
        xwebView.settings.domStorageEnabled = true
        xwebView.loadUrl("" + uri.fragment)

        // R.style.FullscreenDialogStyle
        // android.R.style.Theme_Black_NoTitleBar_Fullscreen
        val dialogAlert = MaterialAlertDialogBuilder(context)
            .setView(xwebView)
            //.setTitle("title")
            //.setMessage("msg: " + s)
            .setPositiveButton("Close", null)
            .setCancelable(false)
            .create()
            .apply {
                setCanceledOnTouchOutside(false)
                show()
            }

        // Make Fullscreen
        // https://stackoverflow.com/questions/2306503/how-to-make-an-alert-dialog-fill-90-of-screen-size
        dialogAlert.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private fun mailTo(context: Context, uri: Uri) {
        mailTo(context, uri, messageReference)
    }



    companion object {
        private const val XSTORY_SCHEME = "xstory"
        private const val XRELOAD_SCHEME = "xreload"
        private const val XCLIPBOARD_SCHEME = "xclipboard"
        private const val MAILTO_SCHEME = "mailto"
        private const val XREQUEST_SCHEME = "xrequest"
        private const val XLOADCARDS_SCHEME = "xloadcards"
        private const val XPOPUPCARD_SCHEMA = "xpopupcard"
        private const val XSHARE_AS_FILE_SCHEME = "xshareasfile"
        private const val XSHARE_AS_CALENDAR_SCHEME = "xshareascalendar"
        private const val XSHARE_AS_MAIL = "xshareasmail"
        private const val XBARCODE = "xbarcode"
        private const val XSHOW_SOURCE = "xshowsource"
        private const val XIMIP = "ximip"
        private const val XPLAY_MEDIA = "xplaymedia"
        private const val XSUBMIT = "xsubmit"

        private fun xrequest(uri: Uri, logger: Logger) {
            val httpUri = uri.buildUpon().scheme("https").build()
            downloadPage(httpUri, logger = logger)
            return
        }

        fun shareAsSmlMail(context: Context, messageReference: MessageReference?, text: String) {
            val i = Intent(context, MessageCompose::class.java)
            i.putExtra(MessageCompose.EXTRA_ACCOUNT, messageReference?.accountId?.value)
            i.putExtra(SMLMessageComposeUtil.IS_SML, true)
            i.setAction(MessageCompose.ACTION_COMPOSE)
            i.putExtra(SMLMessageComposeUtil.SML_PAYLOAD, text)
            context.startActivity(i)
        }
        private fun xshareAsFile(context: Context, uri: Uri, logger: Logger) {
            val base64 = uri.authority
            val data: ByteArray = Base64.decode(base64, Base64.NO_WRAP + Base64.URL_SAFE)
//        val text = String(data, charset("UTF-8"))
            val fileName = uri.getQueryParameter("fileName")
            shareAsFile(context, fileName, data, logger)
        }

        fun shareAsFile(context: Context, fileName: String?, data: ByteArray, logger: Logger) {
            val applicationContext = context.applicationContext
            val directory = File(applicationContext.cacheDir, "temp")
            if (!directory.exists()) {
                if (!directory.mkdir()) {
                    logger.error(TAG) { "Error creating directory: $directory.absolutePath" }
                    return
                }
            }
            // todo: deduplicate temp file writing code
            val jsonFile = File(directory, fileName ?: "sml.json")
            jsonFile.writeBytes(data)

            //        val internalFileUri = DecryptedFileProvider.getUriForProvidedFile(context, jsonFile, null, null)
            val sharableUri = AttachmentTempFileProvider.getUriForFile(
                context,
                "${context.packageName}.tempfileprovider",
                jsonFile,
                "sml1.json",
            )
            //        val sharableUri = AttachmentTempFileProvider.createTempUriForContentUri(context, Uri.fromFile(jsonFile), "sml1.json")

            val sendIntent: Intent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_STREAM, sharableUri)
                type = "application/json+ld"

                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val shareIntent = Intent.createChooser(sendIntent, "Share SML")
            context.startActivity(shareIntent, null)
            // todo the above contains some duplicate code from AttachmentTempFileProvider. It does not contain the cleanup code.
        }

        private fun xshareAsCal(context: Context, uri: Uri, logger: Logger) {
            val base64 = uri.authority
            val data: ByteArray = Base64.decode(base64, Base64.NO_WRAP + Base64.URL_SAFE)
            val text = String(data, charset("UTF-8"))
            val json = JSONObject(text)
            shareAsCal(context, json, logger)
        }

        fun shareAsCal(context: Context, json: JSONObject, logger: Logger) {
            val cal = calendarFromJsonLd(json, logger)
            val calText = cal.toString()

            viewTextAsFile(context, calText, "ical", "text/calendar", logger)
        }

        fun showSource(
            context: Context,
            webViewClient: WebViewClient?,
            clipboardManager: ClipboardManager?,
            json: String) {
            val xwebView: WebView?
            if (webViewClient != null) {
                xwebView = WebView(context)
                xwebView.visibility = View.VISIBLE
                xwebView.webViewClient = webViewClient

                xwebView.loadDataWithBaseURL("about:blank", json, "application/json", "utf-8", null)
            } else {
                xwebView = null
            }


            val dialogAlert = MaterialAlertDialogBuilder(context)
                .apply {
                    if (xwebView != null) {
                        setView(xwebView)
                    } else {
                        setMessage(json)
                    }
                    setNegativeButton(
                    "Copy to Clipboard",
                        ) { _, _ -> clipboardManager?.setText("Copied jsonld", json) }
                    setPositiveButton("Close", null)
                    setCancelable(false)
                }
                .create()
                .apply {
                    setCanceledOnTouchOutside(false)
                    show()
                }
            dialogAlert.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

        private fun openBarcode(context: Context, uri: Uri) {
            // todo needs to actually use data from uri for qr code
            var data: String? = null
            try {
                uri.getQueryParameter("format")
                data = uri.getQueryParameter("data")
            } catch (_: NullPointerException) {}
            val bcbp =
                "M1TEST/HIDDEN E8OQ6FU FRARLGLH 4010 012C004D0001 35C>2180WM6012BLH 2922023642241060 LH *30600000K09"
            val bm = generatBarcodeImage(data ?: bcbp, BarcodeFormat.PDF_417, 600, 400)
            val v = ImageView(context)
            v.setImageBitmap(bm)
            val dialogAlert = MaterialAlertDialogBuilder(context)
                .setView(v)
                //.setTitle("title")
                //.setMessage("msg: " + s)
                .setPositiveButton("Close", null)
                .setCancelable(false)
                .create()
                .apply {
                    setCanceledOnTouchOutside(false)
                    show()
                }

            // Make Fullscreen
            // https://stackoverflow.com/questions/2306503/how-to-make-an-alert-dialog-fill-90-of-screen-size
            dialogAlert.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        fun openQRCode(context: Context, tokenUri: Uri) {
            // todo check if scheme is "qrCode"
            val data = tokenUri.schemeSpecificPart

            val width = 512
            val (barcodeFormat: BarcodeFormat, height: Int) = when (tokenUri.scheme) {
                "qrCode", "qrcode" -> Pair(BarcodeFormat.QR_CODE, width)
                "aztecCode", "azteccode", "aztec" -> Pair(BarcodeFormat.AZTEC, width)
                "barcode128" -> Pair(BarcodeFormat.CODE_128, width / 6)
                "datamatrix" -> Pair(BarcodeFormat.DATA_MATRIX, width)
                "pdf417" -> Pair(BarcodeFormat.PDF_417, width / 4)
                "code39" -> Pair(BarcodeFormat.CODE_39, width / 6)
                "ean13" -> Pair(BarcodeFormat.EAN_13, width / 6)
                "itf" -> Pair(BarcodeFormat.ITF, width / 6)
                "codabar" -> Pair(BarcodeFormat.CODABAR, width / 6)
                else -> {
                    Pair(BarcodeFormat.QR_CODE, width)
                }
            }
            val bm = generatBarcodeImage(data, barcodeFormat, width, height)
            val v = ImageView(context)
            v.setImageBitmap(bm)
            v.setPadding(/* left = */ 0, /* top = */ 48, /* right = */ 0, /* bottom = */ 0)
            val dialogAlert = MaterialAlertDialogBuilder(context)
                .setView(v)
                //.setTitle("title")
                //.setMessage("msg: " + s)
                .setPositiveButton("Close", null)
                .setCancelable(false)
                .create()
                .apply {
                    setCanceledOnTouchOutside(false)
                    show()
                }
            dialogAlert.window?.setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

        private fun generatBarcodeImage(
            barcodeText: String, barcodeFormat: BarcodeFormat, width: Int, height: Int
        ): Bitmap {
            val barcodeWriter = MultiFormatWriter()
            val bitMatrix: BitMatrix = barcodeWriter.encode(barcodeText, barcodeFormat, width, height)

            // Needs java.awt.image.BufferedImage
//        MatrixToImageWriter.toBufferedImage(bitMatrix)

//        val barcodeOutputStream = ByteArrayOutputStream();
//        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", barcodeOutputStream)

            val pixels = setBitmapPixels(bitMatrix)
            val bitmap = encodeBitmap(pixels, bitMatrix.width, bitMatrix.height)

            return bitmap
        }

        private fun setBitmapPixels(bitMatrix: BitMatrix): IntArray {
            val pixels = IntArray(bitMatrix.width * bitMatrix.height)

            for (y in 0 until bitMatrix.height) {
                val offset = y * bitMatrix.width
                for (x in 0 until bitMatrix.width)
                    pixels[offset + x] = if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE
            }
            return pixels
        }

        private fun encodeBitmap(pixels: IntArray, width: Int, height: Int): Bitmap {
            val bitmap = createBitmap(width, height)
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            return bitmap
        }

        fun imipInteract(
            json: JSONObject,
            action: IMIPAction?,
            messageReference: MessageReference?,
            generalSettingsManager: GeneralSettingsManager,
            context: Context,
            logger: Logger
        ) {
            val cal = calendarFromJsonLd(json, logger)
            val accountId = account(messageReference)
            if (accountId != null && action != null) {
                imipInteract(cal, action, accountId, generalSettingsManager, context, logger)
            }
        }

        /**
         * If accept saves modified (to reflect accept) cal to calendar (via open ics file).
         * In all cases send reply imip email (with further modified cal).
         */
        private fun imipInteract(
            cal: Calendar?,
            action: IMIPAction,
            accountId: AccountId,
            generalSettingsManager: GeneralSettingsManager,
            context: Context,
            logger: Logger
        ) {
            val accountManager: LegacyAccountManager = DI.get(LegacyAccountManager::class.java)
            val account = accountManager.findById(accountId) ?: return

            // TODO: Add to calendar via intent, and on return send email.
            //                val attendees = cal?.componentList?.get<VEvent>()?.map { it.attendees }?.flatten()
            val event = cal?.componentList?.all?.filterIsInstance<VEvent>()?.firstOrNull()
            if (event != null) {
                val summary = event.propertyList.get<Summary>(Property.SUMMARY).firstOrNull()?.value
                val organizer = event.propertyList.get<Organizer>(Property.ORGANIZER).firstOrNull()
                val organizerName = organizer?.parameterList?.get<Cn>(Parameter.CN)?.firstOrNull()?.value
                val organizerEmail = organizer?.calAddress?.schemeSpecificPart
                if (!organizerEmail.isNullOrEmpty()) {
                    // todo: can't send email if organizer email is null or empty. Show some sort of error?
                    val userAttendee = findAndUpdateAccountEmailInAttendees(event, action.partStat, account.email)
                    if (action != IMIPAction.Decline) {
                        val calTextToSave = cal.toString()
                        viewTextAsFile(context, calTextToSave, "ical", "text/calendar", logger)
                    }
                    if (userAttendee == null) {
                        showToast(context, "You are not part of the attendees. Not sending an email")
                        return
                    }
                    // this replaces all attendees with userAttendee
                    event.replace<VEvent>(userAttendee)
                    cal.replace<Calendar>(Method("REPLY"))
                    @SuppressLint("ObsoleteSdkInt")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val current = Instant.now()
                        event.replace<VEvent>(LastModified(current))
                        event.replace<VEvent>(DtStamp(current))
                    }
                    val resourceProvider = DI.get(CoreResourceProvider::class.java)
                    val ua = resourceProvider.userAgent()
                    cal.replace<Calendar>(ProdId("-//$ua//EN")) //todo: should probably be something like -//comapy//appname/langcode
                    val calTextToReply = cal.toString()
                    val messageBuilder = SimpleSmlMessageBuilder.newInstance()
                    val contentType = contentType("text/calendar", "utf-8", null)
                    MimeParameterEncoder.encode("text/calendar", mapOf("charset" to "utf-8", "method" to "REPLY"))
                    val body = TextBody(calTextToReply.replace("\r\n", "\n").replace("\n", "\r\n"))
                    val dedicatedJsonMultipart = MimeBodyPart.create(body, contentType)
                    dedicatedJsonMultipart.setEncoding("8bit")
                    val subject = action.verb + ": " + (summary ?: "")
                    messageBuilder
                        .setPlainText("${account.senderName} has ${action.verb.lowercase(Locale.getDefault())} your invitation")
                        .setSubject(subject)
                        .setSentDate(Date())
                        .setHideTimeZone(generalSettingsManager.getConfig().privacy.isHideTimeZone)
//                    .setHideTimeZone(preferenceManager.getConfig().privacy.isHideTimeZone)
                        .setIdentity(account.identities.first()) // todo if the account has multiple identities
                        .setMessageFormat(SimpleMessageFormat.TEXT)
                        .setTo(listOf(Address(organizerEmail, organizerName)))
                    messageBuilder.setAdditionalAlternatePart(dedicatedJsonMultipart)
                    messageBuilder.buildAsync(
                        object : Callback {
                            override fun onMessageBuildSuccess(message: MimeMessage?, isDraft: Boolean) {
                                val messagingController = DI.get(MessagingController::class.java)
                                messagingController.sendMessage(accountId, message, subject, null)
                                showToast(context, action.verb)
                            }

                            override fun onMessageBuildCancel() {
                                logger.warn(TAG) { "Cancelled sending message"}
                            }

                            override fun onMessageBuildException(me: MessagingException?) {
                                logger.error(TAG, me) { "Error sending message" }
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.send_failed_reason, me?.localizedMessage ?: ""),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }

                            override fun onMessageBuildReturnPendingIntent(
                                pendingIntent: PendingIntent?,
                                requestCode: Int,
                            ) {
                                //todo MessageCompose uses  OpenPgpIntentStarter.startIntentSenderForResult here,
                                //   which requires an activity, so cannot copy that here.
                            }
                        },
                    )
                }
            }
        }

        private fun xPlayMedia(context: Context, uri: Uri) {
            val base64 = uri.authority
            val data: ByteArray = Base64.decode(base64, Base64.NO_WRAP + Base64.URL_SAFE)
            val contentUrl = String(data)
            val contentUrlAsUri = contentUrl.toUri()
            val mediaType = uri.getQueryParameter("mediaType") // i.e. "audio" or "video"
            playMedia(context, mediaType, contentUrlAsUri)
        }

        fun playMedia(context: Context, mediaType: String?, contentUri: Uri) {
            val sendIntent: Intent = Intent().apply {
                action = Intent.ACTION_VIEW
                setDataAndType(contentUri, "$mediaType/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP) // https://stackoverflow.com/a/18188955
            }

            //        val shareIntent = Intent.createChooser(sendIntent, "Share SML")
            context.startActivity(sendIntent, null)
        }

        /**
         * @param partStat is set for the PARTSTAT of the attendee.
         * @param verb is used for subject line ("Accepted: <Event summary>"),
         * and plaintext ("<name> has accepted your invitation").
         */
        enum class IMIPAction(val partStat: String, val verb: String) {
            Accept(partStat = "ACCEPTED", verb = "Accepted"),
            Decline(partStat = "DECLINED", verb = "Declined"),
            Tentative(partStat = "TENTATIVE", verb = "Tentative");
        }


        private fun calendarFromJsonLd(json: JSONObject, logger: Logger): Calendar? {
            val originalICalText = json.optString("originalICal")
            if (originalICalText.isNotEmpty()) {
                val cbuilder = CalendarBuilder()
                try {
                    val originalIcal = cbuilder.build(originalICalText.reader())
                    if (originalIcal != null) {
                        return originalIcal
                    } else {
                        logger.error(TAG) { "Json had originalVEvent property, but parsing failed" }
                    }
                } catch (e: Exception) {
                    logger.error(TAG, e) { "Could not parse original VEvent" }
                }
            }
            val event = vEventFromJsonLd(json, logger)

            val cal = Calendar().add<ComponentContainer<CalendarComponent>>(event)
            //        val module = SimpleModule()
            //        module.addDeserializer(Calendar::class.java, JCalMapper(VEvent::class.java))
            //        val mapper = ObjectMapper();
            //        mapper.registerModule(module);
            return cal as Calendar?
        }

        private fun vEventFromJsonLd(json: JSONObject, logger: Logger): VEvent {
            val event = VEvent()
            val id = json.optString("@id")
            if (id.isNotEmpty()) {
                event.add<PropertyContainer>(Uid(id))
            }
            val type = json.optString("@type")
            val name = json.optString("name", type)
            if (name.isNotEmpty()) {
                event.add<PropertyContainer>(Summary(name))
            }
            val description = json.optString("description")
            if (description.isNotEmpty()) {
                event.add<PropertyContainer>(Description(description))
            }
            val url = json.opt("url")
            if (url is URI) {
                event.add<PropertyContainer>(Url(url))
            } else if (url is String && url.isNotEmpty()) {
                event.add<PropertyContainer>(Url(Uris.create(url)))
            }
            val startTime = json.optString("startTime")
            val startDate = json.optString("startDate", startTime)
            if (startDate.isNotEmpty()) {
                @SuppressLint("ObsoleteSdkInt")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        if (startDate.contains("+")) {
                            val dt = ZonedDateTime.parse(startDate)
                            event.add<PropertyContainer>(DtStart(dt))
                        } else {
                            event.add(DtStart<LocalDateTime>(startDate))
                        }
                    } catch (
                        e: DateTimeParseException,
                    ) {
                        logger.error(TAG, e) { "Error parsing start date ($startDate)" }
                    }
                }
            }
            val endTime = json.optString("endTime")
            val endDate = json.optString("endDate", endTime)
            if (endDate.isNotEmpty()) {
                @SuppressLint("ObsoleteSdkInt")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        if (endDate.contains("+")) {
                            val dt = ZonedDateTime.parse(endDate)
                            event.add(DtEnd(dt))
                        } else {
                            event.add<PropertyContainer>(DtEnd<LocalDateTime>(endDate))
                        }
                    } catch (
                        e: DateTimeParseException,
                    ) {
                        logger.error(TAG, e) { "Error parsing end date ($endDate)" }
                    }
                }
            }
            val location = json.opt("location")
            if (location is String) {
                if (location.isNotEmpty()) {
                    event.add<PropertyContainer>(Location(location))
                }
            } else if (location is JSONObject) {
                val locationName = location.optString("name")
                val locationAddress = location.opt("address")
                if (locationName.isNotEmpty()) {
                    event.add(Location(locationName))
                } else if (locationAddress is String && locationAddress.isNotEmpty()) {
                    event.add<PropertyContainer>(Location(locationAddress))
                } else if (locationAddress is JSONObject) {
                    val locationAddressParts = mutableListOf<String>()
                    locationAddress.keys().forEach {
                        val value = locationAddress.get(it)
                        if (value is String) {
                            locationAddressParts.add(value)
                        }
                    }
                    val locationAddressText = locationAddressParts.joinToString { "\n" }
                    event.add<PropertyContainer>(Location(locationAddressText))
                }
            }
            return event
        }

        private fun findAndUpdateAccountEmailInAttendees(event: VEvent, partStat: String, email: String): Attendee? {
            // the user currently interacting with this mail as an attendee of the event
            var userAttendee: Attendee? = null
            for (attendee in event.attendees) {
                if (attendee.calAddress.schemeSpecificPart == email) {
                    attendee.replace<Property>(PartStat(partStat))
                    attendee.remove<Property>(Rsvp(true))

                    userAttendee = attendee
                }
            }
            return userAttendee
        }

        @Suppress("SameParameterValue")
        private fun viewTextAsFile(context: Context, text: String, extension: String, mimeType: String, logger: Logger) {
            val applicationContext = context.applicationContext
            val directory = File(applicationContext.cacheDir, "temp")
            if (!directory.exists()) {
                if (!directory.mkdir()) {
                    logger.error(TAG) {"Error creating directory: ${directory.absolutePath}" }
                    return
                }
            }
            val textFile = File(directory, "${text.encodeUtf8().sha1().hex()}.$extension")
            textFile.writeText(text)
            // todo the above contains some duplicate code from AttachmentTempFileProvider. It does not contain the cleanup code.

            //        val internalFileUri = DecryptedFileProvider.getUriForProvidedFile(context, jsonFile, null, null)
            //        val sharableUri = AttachmentTempFileProvider.getUriForFile(context, "${context.packageName}.tempfileprovider", jsonFile, "sml1.json")
            val sharableUri =
                AttachmentTempFileProvider.createTempUriForContentUri(
                    context,
                    Uri.fromFile(textFile),
                    "event.$extension",
                )
            val sendIntent: Intent = Intent().apply {
                action = Intent.ACTION_VIEW
                setDataAndType(sharableUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            //        val shareIntent = Intent.createChooser(sendIntent, "Share SML")
            context.startActivity(sendIntent, null)
        }

        private fun showToast(context: Context, message: String) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }

        private fun account(messageReference: MessageReference?): AccountId? {
           return messageReference?.accountId
        }

        fun downloadPage(httpUri: Uri, logger: Logger): Pair<String?, String?> {
            val client = OkHttpClient()
            var pageSrc: String? = null
            var okErr: String? = null
            try {
                val request: Request = Builder()
                    .url(httpUri.toString()).build()
                client.newCall(request).execute().use { response ->
                    pageSrc = response.body.string()
                    logger.debug(TAG){ "Got response from $httpUri: $pageSrc" }
                }
            } catch (e: java.lang.Exception) {
                okErr = e.message
                logger.error(TAG, e) { "Couldn't get: $httpUri" }
            }
            return Pair(pageSrc, okErr)
        }

        fun sendDataRequest(data: JSONObject, target: String, method: String = "PATCH", logger: Logger): Pair<String?, String?> {
            val jsonMediaType = "application/json".toMediaTypeOrNull()
            val patchBody = data.toString()
                .toRequestBody(jsonMediaType)

            val client = OkHttpClient()
            var pageSrc: String?
            var jsonSrc: String? = null
            var okErr: String? = null
            try {
                val request: Request = Builder()
                    .url(target)
                    .method(method, patchBody)
                    .build()
                client.newCall(request).execute().use { response ->
                    pageSrc = response.body.string()
                    logger.debug(TAG) { "Got response from $target:\n$pageSrc" }
//                        if (response.body!!.contentType()?.equals(jsonMediaType) == true) {
                    jsonSrc = pageSrc
//                        } else {
//                            okErr = "Response is not json"
//                            Log.d("Response is not json (%s)\n%s", target, pageSrc)
//                        }
                }
            } catch (e: java.lang.Exception) {
                okErr = e.message
                logger.debug(TAG, e) { "Couldn't get: $target" }
            }
            return Pair(jsonSrc, okErr)
        }

        fun mailTo(context: Context, uri: Uri, messageReference: MessageReference?) {
//                val actionQuery = uri.getQueryParameters("action") //for some reason this throws an exception
            val query = uri.query
            if (query != null && query.contains("action")) {
                val schemaSpecific = uri.schemeSpecificPart
                val end = schemaSpecific.indexOf('?')
                val recipient = Uri.decode(schemaSpecific.substring(0, end))
                val requestAction = query.substring(query.indexOf('=') + 1, query.length)
                val smlPayload = SmlMessageUtil.getApproveDenyPayload(requestAction)
                if (smlPayload != null) {
                    val mc = DI.get(MessagingController::class.java)
                    val accountId = account(messageReference)
                    val accountManager: LegacyAccountManager = DI.get(LegacyAccountManager::class.java)
                    val account = accountId?.let { accountManager.findById(it) }
                    if (account != null) {
                        val builder = SmlMessageUtil.createSMLMessageBuilder(
                            listOf(smlPayload),
                            account.smlVariant,
                        )
                        val to = Address.parse(recipient) // todo error handling for this
                        builder.setTo(to.toList())
                        builder.setSubject(requestAction)
                        builder.setIdentity(account.identities.first()) // todo this also is not clean, but we want no interaction, so how would we pick the identity
                        builder.buildAsync(
                            object : Callback {
                                override fun onMessageBuildSuccess(message: MimeMessage?, isDraft: Boolean) {
                                    mc.sendMessage(accountId, message, requestAction, null)
                                    Toast.makeText(context, "Sent $requestAction", Toast.LENGTH_SHORT)
                                        .show()
                                    //todo show success when done
                                }

                                override fun onMessageBuildCancel() {
                                    //                                    TODO("Not yet implemented")
                                }

                                override fun onMessageBuildException(exception: MessagingException?) {
                                    //                                    TODO("Not yet implemented")
                                }

                                override fun onMessageBuildReturnPendingIntent(
                                    pendingIntent: PendingIntent?,
                                    requestCode: Int,
                                ) {
                                    //                                    TODO("Not yet implemented")
                                }
                            },
                        )
                    } else {
                        // todo show non-success
                    }
                } else {
                    // todo show non-success
                }

                ////                    val bundle = Bundle();
                ////                    bundle.putString("recipient", recipient)
                ////                    bundle.putString("action", requestAction)
                //                    val intent = Intent(webView.context, MessageCompose::class.java).apply {
                //                        action = MessageCompose.ACTION_COMPOSE_APPROVE
                //                        data = uri
                //                    }.putExtra("recipient", recipient).putExtra("requestAction", requestAction)
                ////                        .putExtra(MessageCompose.IS_SML, true)
                //                    webView.context.startActivity(intent)
            } else {
                openUrl(context, uri)
            }
        }

        // Copied over from K9WebViewClient
        fun openUrl(context: Context, uri: Uri) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                putExtra(Browser.EXTRA_APPLICATION_ID, context.packageName)
                putExtra(Browser.EXTRA_CREATE_NEW_TAB, true)

                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
            }

            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
//                Log.d(e, "Couldn't open URL: %s", uri)
                Toast.makeText(context, R.string.error_activity_not_found, Toast.LENGTH_LONG).show()
            }
        }
        fun createPollActionData(
            context: Context,
            action: String,
            actionOption: Any?,
            messageReference: MessageReference?,
        ): JSONObject? {
            val accountId =  account(messageReference)
            if (accountId == null) {
                showToast(context, "Cannot get account information (needed to vote)")
                return null
            }

            val accountManager: LegacyAccountManager = DI.get(LegacyAccountManager::class.java)
            val account = accountManager.findById(accountId)
            val name = account?.identities?.firstOrNull()?.name ?: account?.name
            val email = account?.identities?.firstOrNull()?.email ?: account?.email
            val actionData = JSONObject().apply {
                put("@context", "https://schema.org")
                put("@type", if (action == "submit") "ChooseAction" else "UpdateAction")
                if (action != "submit") put("name", action)
                put(
                    "agent",
                    JSONObject().apply {
                        put("@type", "Person")
                        put("name", name)
                        put("email", email)
                    },
                )
                if (action == "submit") put("actionOption", actionOption)
            }
            return actionData
        }

        fun downloadCards(
            context: Context,
            urls: List<String>,
            webViewClient: WebViewClient,
            maxCards: Int = 5,
            logger: Logger,
        ) {
            val ld2hRenderer = MustacheRenderer()
            val renderedDisplayHTMLs = ArrayList<String>()
            val typesToSkip = arrayOf("Organization", "NewsMediaOrganization", "WebSite", "BreadcrumbList", "WebPage")
            for (url in urls) {
                if (renderedDisplayHTMLs.size >= maxCards) {
                    break
                }
                val (htmlSrc: String?, okErr: String?) = downloadPage(url.toUri(), logger = logger)
                if (htmlSrc != null) {
                    var data = StructuredDataExtractionUtils.parseStructuredDataPart(htmlSrc, StructuredSyntax.JSON_LD)
                    if (data.isEmpty()) {
                        data = StructuredDataExtractionUtils.parseStructuredDataPart(htmlSrc, StructuredSyntax.MICRODATA)
                    }
                    if (data.isNotEmpty()) {
                        for (structuredData in data) {
                            if (renderedDisplayHTMLs.size >= maxCards) {
                                break
                            }
                            val jsonObject = structuredData.json
                            val type = jsonObject.optString("@type")
                            if (typesToSkip.contains(type)) {
                                continue
                            }
                            // Add button to share structured data as email
                            val webUrlButtonDesc = SMLUtil.getWebUrlButtonDesc(jsonObject)
                            val shareAsFileButtonDesc = SMLUtil.getShareAsFileButtonDesc(jsonObject, type)
                            val shareAsMailButtonDesc = SMLUtil.getShareAsMailButtonDesc(jsonObject)
                            val ld2hRenderResult = ld2hRenderer.render(
                                jsonObject,
                                listOf(webUrlButtonDesc, shareAsFileButtonDesc, shareAsMailButtonDesc),
                            )
                            if (ld2hRenderResult != null) {
                                renderedDisplayHTMLs.add(ld2hRenderResult)
                            }
                        }
                    } else {
                        showToast(context, "Could not load cards")
                    }
                } else {
                    showToast(context, "Got no content ($okErr)")
                }
            }
            if (renderedDisplayHTMLs.isNotEmpty()) {
                showRenderedCardsPopup(context, renderedDisplayHTMLs, webViewClient)
            }
        }

        fun popupcard(
            context: Context,
            uri: Uri,
            webViewClient: WebViewClient,
            logger: Logger,
        ) {
            val encodedJsons = uri.schemeSpecificPart.split(",")
            val decodedJsonTexts = encodedJsons.map { String(Base64.decode(it, Base64.NO_WRAP + Base64.URL_SAFE)) }
            val ld2hRenderer = MustacheRenderer()
            val renderedDisplayHTMLs = ArrayList<String>()
            for (decodedJsonText in decodedJsonTexts) {
                val jsonObject: JSONObject
                try {
                    jsonObject = JSONObject(decodedJsonText)
                } catch (e: JSONException) {
                    logger.error(TAG, throwable = e, message = { "Error parsing decoded json" })
                    continue
                }

                val type = jsonObject.optString("@type")
                // Add button to share structured data as email
                val webUrlButtonDesc = SMLUtil.getWebUrlButtonDesc(jsonObject)
                val shareAsFileButtonDesc = SMLUtil.getShareAsFileButtonDesc(jsonObject, type)
                val shareAsMailButtonDesc = SMLUtil.getShareAsMailButtonDesc(jsonObject)
                val ld2hRenderResult =
                    ld2hRenderer.render(jsonObject, listOf(webUrlButtonDesc, shareAsFileButtonDesc, shareAsMailButtonDesc))
                if (ld2hRenderResult != null) {
                    renderedDisplayHTMLs.add(ld2hRenderResult)
                }
            }
            if (renderedDisplayHTMLs.isNotEmpty()) {
                showRenderedCardsPopup(context, renderedDisplayHTMLs, webViewClient)
            }
        }

        @SuppressLint("SetJavaScriptEnabled")
        private fun showRenderedCardsPopup(context: Context, renderedDisplayHTMLs: List<String>, webViewClient: WebViewClient) {
            val xwebView = WebView(context) // findViewById(R.id.webview)

            xwebView.visibility = View.VISIBLE
            xwebView.settings.javaScriptEnabled = true
            xwebView.settings.domStorageEnabled = true
            xwebView.webViewClient = webViewClient

            val result = renderedDisplayHTMLs.joinToString("\n")
            //        val css = """<head>
            //            <link href="https://unpkg.com/material-components-web@latest/dist/material-components-web.min.css" rel="stylesheet">
            //            <script src="https://unpkg.com/material-components-web@latest/dist/material-components-web.min.js"></script>
            //            <link rel="stylesheet" href="https://fonts.googleapis.com/icon?family=Material+Icons">
            //            <link rel="stylesheet" href="https://fonts.googleapis.com/css?family=Roboto+Mono">
            //            <link rel="stylesheet" href="https://fonts.googleapis.com/css?family=Roboto:300,400,500,600,700">
            //    </head>"""
            val css = SMLUtil.css()
            val htmlToDisplay = "<!DOCTYPE html>$css<html><body>$result</body></html>"
            xwebView.loadDataWithBaseURL("about:blank", htmlToDisplay, "text/html", "utf-8", null)

            // R.style.FullscreenDialogStyle
            // android.R.style.Theme_Black_NoTitleBar_Fullscreen
            val dialogAlert = MaterialAlertDialogBuilder(context)
                .setView(xwebView)
                //.setTitle("title")
                //.setMessage("msg: " + s)
                .setPositiveButton("Close", null)
                .setCancelable(false)
                .create()
                .apply {
                    setCanceledOnTouchOutside(false)
                    show()
                }

            // Make Fullscreen
            // https://stackoverflow.com/questions/2306503/how-to-make-an-alert-dialog-fill-90-of-screen-size
            dialogAlert.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
    }
}
