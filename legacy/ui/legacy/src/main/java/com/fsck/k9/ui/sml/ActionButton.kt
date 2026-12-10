package com.fsck.k9.ui.sml

import android.content.Context
import android.net.Uri
import android.util.Patterns
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AssistantDirection
import androidx.compose.material.icons.automirrored.outlined.ForwardToInbox
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.net.toUri
import app.k9mail.legacy.di.DI.get
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.helper.ClipboardManager
import com.fsck.k9.helper.MailTo
import com.fsck.k9.sml.SMLUtil.findAllLocations
import com.fsck.k9.sml.SMLUtil.findAllRecursive
import com.fsck.k9.view.SMLWebViewClientExtensions
import java.nio.charset.StandardCharsets
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.preference.GeneralSettingsManager
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val TAG = "ActionButtonUtil"
class ActionButtonUtil(
    private val onReload: ((JSONObject) -> Unit),
    private val clipboardManager: ClipboardManager?,
    private val messageReference: MessageReference?,
    private val webstoryUrlState: MutableState<String?>? = null,
    private val context: Context?, // Most actions won't be able to do anything without context. But it may still be desirable to pass a null context if interaction is not necessary.
): KoinComponent {
    private val generalSettingsManager: GeneralSettingsManager by inject()
    private val logger: Logger by inject()
    /**
     * Creates descriptions of buttons to be included in a rendered card.
     * @param jsonObject the cards schema
     * @return the button descriptions
     */
    fun getButtons(jsonObject: JSONObject): MutableList<ActionButton> {
        val buttons: MutableList<ActionButton> = ArrayList()
        val type = jsonObject.optString("@type")
        val potentialActions = jsonObject.opt("potentialAction")
        if (potentialActions != null) {
            if (potentialActions is JSONObject) {
                handleExistingPotentialAction(potentialActions, buttons)
            } else if (potentialActions is JSONArray) {
                for (i in 0..<potentialActions.length()) {
                    val potentialAction = potentialActions.opt(i)
                    if (potentialAction is JSONObject) {
                        handleExistingPotentialAction(potentialAction, buttons)
                    }
                }
            }
        }
        val audioButtonDesc = getAudioContentButtonDesc(jsonObject)
        if (audioButtonDesc != null) {
            buttons.add(audioButtonDesc)
        }
        val videoButtonDesc = getVideoContentButtonDesc(jsonObject)
        if (videoButtonDesc != null) {
            buttons.add(videoButtonDesc)
        }
        val webUrlButtonDesc = getWebUrlButtonDesc(jsonObject)
        buttons.addAll(webUrlButtonDesc)
        if (shouldMakeSharableAsFile(type)) {
            val shareAsFileButtonDesc = getShareAsFileButtonDesc(jsonObject, type)
            buttons.add(shareAsFileButtonDesc)
        }
        if (isEvent(type) || hasStartAndEndDate(jsonObject)) {
            val meetButtonDesc = getMeetButtonDesc(jsonObject)
            if (meetButtonDesc != null) {
                buttons.add(meetButtonDesc)
            }
            val eventButtonDesc = getEventButtonDescs(jsonObject)
            buttons.addAll(eventButtonDesc)
        }
        if (!isPoll(type)) {
            // try to get phone number
            try {
                val telephone: MutableList<Any?> = findAllRecursive(jsonObject, "telephone")
                for (phone in telephone) {
                    // todo: we might at some point if value is a JSONObject or JSONArray, still return it/ all of its values
                    if (phone is String) {
                        buttons.add(ActionButton(null, Icons.Outlined.Phone) { invokeUri("tel:$phone".toUri()) })
                    }
                }
                val phones: MutableList<Any?> = findAllRecursive(jsonObject, "phone")
                for (phone in phones) {
                    // todo: we might at some point if value is a JSONObject or JSONArray, still return it/ all of its values
                    if (phone is String) {
                        buttons.add(ActionButton(null, Icons.Outlined.Phone) { invokeUri("tel:$phone".toUri()) })
                    }
                }
            } catch (e: JSONException) {
                logger.error(TAG, e) { "Error trying to add phone button descriptions" }
            }
            // try to get mail
            try {
                val mails: MutableList<Any?> = findAllRecursive(jsonObject, "email")
                for (email in mails) {
                    // todo: we might at some point if value is a JSONObject or JSONArray, still return it/ all of its values
                    if (email is String) {
                        buttons.add(ActionButton(null, Icons.Outlined.Mail) { invokeUri("mailto:$email".toUri()) })
                    }
                }
            } catch (e: JSONException) {
                logger.error(TAG, e) { "Error trying to add phone button descriptions" }
            }
        }

        // get all qr codes to display
        val ticketTokens: MutableList<Any?> = findAllRecursive(jsonObject, "ticketToken")
        for (ticketToken in ticketTokens) {
            if (ticketToken is String) {
                buttons.add(ActionButton(null, Icons.Outlined.QrCode) {
                    if (context != null) {
                        SMLWebViewClientExtensions.openQRCode(context, ticketToken.toUri())
                    }
                })
            }
        }
        // try to get Place/ Map
        try {
            findAllLocations(jsonObject) { latitude, longitude ->
                // todo the geo uris are hardcoded at the moment
                buttons.add(
                    ActionButton(
                        null,
                        Icons.AutoMirrored.Outlined.AssistantDirection,
                    ) { invokeUri("google.navigation:q=$latitude,$longitude".toUri()) },
                )
                buttons.add(ActionButton(
                    null,
                    Icons.Outlined.Map
                ) { invokeUri("geo:$latitude,$longitude".toUri()) }
                )

            }
        } catch (e: JSONException) {
            logger.error(TAG,e) { "Error trying to add geo button descriptions" }
        }
        if (shouldMakeSharableAsMail(type)) {
            val shareAsMailButtonDesc = getShareAsMailButtonDesc(jsonObject)
            buttons.add(shareAsMailButtonDesc)
        }
        val liveUri = jsonObject.optString("liveUri")
        if (liveUri.isNotEmpty()) {
            val reloadButtonDesc = getReloadButtonDesc(liveUri)
            buttons.add(reloadButtonDesc)
        }


        var debugView = false
        val accountManager = get(LegacyAccountManager::class.java)
        val accountId = messageReference?.accountId
        if (accountId != null) {
            val account = accountManager.findById(accountId)
            if (account != null) {
                debugView = account.debugView
            }
        }
        if (debugView) {
            buttons.add(ActionButton(
                label = "Show source",
                icon = Icons.Outlined.DataObject,
                hideInOverflow = true
            ) {
                context?.let { SMLWebViewClientExtensions.showSource(it, null, clipboardManager, jsonObject.toString(2)) }
            })
        }


        //        buttons.add(new ActionButton("Call", "tel:124"));
//        buttons.add(new ActionButton("Story", "xstory:#https://cdn.prod.www.spiegel.de/stories/66361/index.amp.html"));
        return buttons
    }

    fun getAudioContentButtonDesc(jsonObject: JSONObject): ActionButton? {
        val mediaType = "audio"
        return getMediaContentButtonDesc(jsonObject, mediaType, Icons.Outlined.MusicNote)
    }

    fun getVideoContentButtonDesc(jsonObject: JSONObject): ActionButton? {
        val mediaType = "video"
        return getMediaContentButtonDesc(jsonObject, mediaType, Icons.Outlined.PlayCircle)
    }

    private fun getMediaContentButtonDesc(
        jsonObject: JSONObject,
        mediaType: String?,
        icon: ImageVector?,
    ): ActionButton? {
        val mediaContentUrl = getMediaContentUrl(jsonObject, mediaType)
        if (mediaContentUrl.isNullOrEmpty()) {
            return null
        }
        return ActionButton(null, icon) {
            if (context != null) {
                SMLWebViewClientExtensions.playMedia(
                    context,
                    mediaType,
                    mediaContentUrl.toUri()
                )
            }
        }
    }

    private fun getMediaContentUrl(jsonObject: JSONObject, mediaType: String?): String? {
        val media = jsonObject.opt(mediaType)
        if (media != null) {
            if (media is JSONArray) {
                for (i in 0..<media.length()) {
                    try {
                        val mediaElement = media.get(i)
                        if (mediaElement is JSONObject) {
                            return getPotentiallyNestedMediaContentUrl(mediaElement, mediaType)
                        }
                    } catch (e: JSONException) {
                        logger.error(TAG,e) { "Error while iteration over audio or video jsonld element" }
                    }
                }
            } else if (media is JSONObject) {
                return getPotentiallyNestedMediaContentUrl(media, mediaType)
            }
        }
        return null
    }

    /**
     * Gets contentUrl either directly from object, or from direct child, but does not recurse
     */
    private fun getPotentiallyNestedMediaContentUrl(media: JSONObject, mediaType: String?): String? {
        var mediaContentUrl = media.optString("contentUrl")
        if (mediaContentUrl.isNotEmpty()) {
            return mediaContentUrl
        } else {
            val innerMedia = media.optJSONObject(mediaType)
            if (innerMedia != null) {
                mediaContentUrl = innerMedia.optString("contentUrl")
                if (mediaContentUrl.isNotEmpty()) {
                    return mediaContentUrl
                }
            }
        }
        return null
    }

    fun getMeetButtonDesc(jsonObject: JSONObject): ActionButton? {
        val description = jsonObject.optString("description")
        if (description.isNotEmpty()) {
            val urlHtmlMatcher = Patterns.WEB_URL.matcher(description)
            while (urlHtmlMatcher.find()) {
                val url = urlHtmlMatcher.group()
                if (url.contains("meet.google.com")) {
                    return ActionButton(null, Icons.Filled.Videocam) { invokeUri(url.toUri()) }
                }
            }
        }
        return null
    }

    fun getEventButtonDescs(jsonObject: JSONObject): MutableList<ActionButton> {
        val iTIPMethod = jsonObject.optString("iTIPMethod")
        val shareEventAsCalendar = ActionButton(null, Icons.Outlined.Event) {
            context?.let {
                SMLWebViewClientExtensions.shareAsCal(
                    it,
                    jsonObject,
                    logger
                )
            }
        }
        return if (iTIPMethod.isEmpty()) {
            mutableListOf(shareEventAsCalendar)
        } else if (iTIPMethod.lowercase() == "request") {
            getIMITActionButtons(jsonObject)
        } else {
            mutableListOf(shareEventAsCalendar)
        }
    }

    private fun getIMITActionButtons(json: JSONObject): MutableList<ActionButton> {
        val imipActionButtons: MutableList<ActionButton> = ArrayList(3)
        imipActionButtons.add(ActionButton("Accept") {
            if (context != null) {
                SMLWebViewClientExtensions.imipInteract(
                    json,
                    SMLWebViewClientExtensions.Companion.IMIPAction.Accept,
                    messageReference,
                    generalSettingsManager,
                    context,
                    logger
                )
            }
        })
        imipActionButtons.add(ActionButton("Decline") {
            if (context != null) {
                SMLWebViewClientExtensions.imipInteract(
                    json,
                    SMLWebViewClientExtensions.Companion.IMIPAction.Accept,
                    messageReference,
                    generalSettingsManager,
                    context,
                    logger
                )
            }
        })
        imipActionButtons.add(ActionButton("Tentative") {
            if (context != null) {
                SMLWebViewClientExtensions.imipInteract(
                    json,
                    SMLWebViewClientExtensions.Companion.IMIPAction.Accept,
                    messageReference,
                    generalSettingsManager,
                    context,
                    logger
                )
            }
        })
        return imipActionButtons
    }

    fun getWebUrlButtonDesc(jsonObject: JSONObject): List<ActionButton> {
        val url = jsonObject.opt("url")
        if (url != null) {
            val uri = url.toString().toUri()
            // returns the music buttons if they are not null
            getMusicButtons(uri)?.let { return it }
            if (uri.lastPathSegment?.contains("amp") == true) {
                val webStoryButton = ActionButton(
                    label = "Story",
                    icon = Icons.Outlined.SlowMotionVideo,
                ) { webstoryUrlState?.value = uri.toString() }
                return listOf(webStoryButton)
            }
            val webUrlButtonDesc = ActionButton(null, Icons.Outlined.Link) { invokeUri(uri) }
            return listOf(webUrlButtonDesc)
        }
        return listOf()
    }

    private fun getMusicButtons(uri: Uri): List<ActionButton>? {
        val authority = uri.authority
        val pathSegments = uri.pathSegments
        // authority = open.spotify.com
        var ret: List<ActionButton>? = null
        if (authority != null && authority.contains("spotify.com")
            && pathSegments.size >= 2 && pathSegments.first().equals("artist")
        ) {
            val spotifyArtistId = pathSegments[1]
            val query =
                """SELECT ?item ?apple ?spotify ?amazon ?discogs ?allmusic ?deezer ?tidal ?soundcloud ?genius ?musicbrainz WHERE {
      ?item wdt:P1902 ?spotify .
      FILTER(?spotify = "$spotifyArtistId")

      OPTIONAL { ?item wdt:P2850 ?apple . }
      OPTIONAL { ?item wdt:P1902 ?spotify . }
      OPTIONAL { ?item wdt:P6276 ?amazon . }
      OPTIONAL { ?item wdt:P1953 ?discogs . }
      OPTIONAL { ?item wdt:P1728 ?allmusic . }
      OPTIONAL { ?item wdt:P2722 ?deezer . }
      OPTIONAL { ?item wdt:P3687 ?tidal . }
      OPTIONAL { ?item wdt:P3040 ?soundcloud . }
      OPTIONAL { ?item wdt:P2373 ?genius . }
      OPTIONAL { ?item wdt:P434 ?musicbrainz . }
    }"""
            // todo will this potentially be called multiple times on recomposition?
            val wikidataUri =
                "https://query.wikidata.org/sparql".toUri().buildUpon().appendQueryParameter("query", query).build()
            val (pageSrc, contentType, _) = downloadUrl(wikidataUri.toString())
            if (contentType?.type.equals("application") && contentType?.subtype?.contains("json") == true && pageSrc != null) {
                try {
                    val wikidataResponseJson = JSONObject(pageSrc)
                    val appleArtistId = wikidataResponseJson
                        .optJSONObject("results")
                        ?.optJSONArray("bindings")
                        ?.optJSONObject(0)
                        ?.optJSONObject("apple")
                        ?.optString("value")
                    val newUrl = "https://music.apple.com/artist/$appleArtistId".toUri()
                    val appleButton =
                        ActionButton("Play on AppleMusic", Icons.Outlined.PlayCircle) { invokeUri(newUrl) }
                    val spotifyButton = ActionButton("Play on Spotify", Icons.Outlined.PlayCircle) { invokeUri(uri) }
    //                        val mainButton = ActionButton(
    //                            label = null,
    //                            icon = Icons.Outlined.PlayCircle,
    //                            nested = NestedButton(listOf(appleButton, spotifyButton)),
    //                            hideInOverflow = false
    //                        ) { invokeUri(newUrl) }
    //                        return listOf(mainButton)
                    ret = listOf(appleButton, spotifyButton)
                } catch (e: JSONException) {
                    logger.error(TAG, e) { "Error trying to parse wikidata response for music buttons" }
                }
            }
        }
        return ret
    }

    fun downloadUrl(url: String): Triple<String?, MediaType?, String?> {
        val client = OkHttpClient()
        var pageSrc: String? = null
        var contentType: MediaType? = null
        var okErr: String? = null
        try {
            val request: Request = Request.Builder()
                .url(url)
                .header("User-Agent", "Yatagarasu for Android") // todo user agent from MUA?
                .addHeader("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                response.body.contentType()
                pageSrc = response.body.string()
                contentType = response.body.contentType()
            }
        } catch (e: Exception) {
            okErr = e.message
        }
        return Triple(pageSrc, contentType, okErr)
    }

    fun getReloadButtonDesc(liveUri: String): ActionButton {
        // todo refresh action
        return ActionButton(null, Icons.Outlined.Replay) {
            val (jsonSrc: String?, okErr: String?) = SMLWebViewClientExtensions.downloadPage(liveUri.toUri(), logger = logger)
            if (okErr != null) {
                if (context != null) {
                    showToast(context, "Http error ($okErr)")
                } // todo use string resources
            } else if (jsonSrc == null) {
                if (context != null) {
                    showToast(context, "Got no content")
                } // todo use string resources
            } else {
                val jsonObject = JSONObject(jsonSrc)
                onReload(jsonObject)
            }
        }
    }

    fun getShareAsMailButtonDesc(jsonObject: JSONObject): ActionButton {
        val jsonText = jsonObject.toString()
        return ActionButton(
            label = "Share as mail",
            icon = Icons.AutoMirrored.Outlined.ForwardToInbox,
            hideInOverflow = true,
        ) {
            if (context != null) {
                SMLWebViewClientExtensions.shareAsSmlMail(context, messageReference, jsonText)
            }
        }
    }

    fun getShareAsFileButtonDesc(jsonObject: JSONObject, fallbackFileName: String): ActionButton {
        val jsonBytes: ByteArray = jsonObject.toString().toByteArray(StandardCharsets.UTF_8)
        val fileName = jsonObject.optString("name", fallbackFileName) + ".json"
        return ActionButton(
            label = "Share as file",
            icon = Icons.Outlined.Share,
            hideInOverflow = true,
        ) {
            if (context != null) {
                SMLWebViewClientExtensions.shareAsFile(context, fileName, jsonBytes, logger)
            }
        }
    }

    private fun handleExistingPotentialAction(
        potentialAction: JSONObject,
        buttons: MutableList<ActionButton>,
    ) {
        when (potentialAction.optString("@type")) {
            "CopyToClipboardAction" -> {
                val name = potentialAction.optString("name", "Copy to clipboard ")
                val description = potentialAction.optString("description")
                if (description.isNotEmpty()) {
                    buttons.add(
                        ActionButton(
                            label = name, icon = Icons.Outlined.ContentPaste,
                        ) {
                            clipboardManager?.setText(
                                description,
                                description
                            ) // todo maybe set a summary text for the clipboard babel
                        },
                    )
                }
            }

            "ConfirmAction" -> {
                val name = potentialAction.optString("name", "Confirm")
                val target = potentialAction.optString("target")
                if (target.isNotEmpty()) {
                    val uri = Uri.parse(target)
                    buttons.add(ActionButton(label = name) { invokeUri(uri) })
                }
            }

            "CancelAction" -> {
                val name = potentialAction.optString("name", "Deny")
                val target = potentialAction.optString("target")
                if (target.isNotEmpty()) {
                    val uri = Uri.parse(target)
                    buttons.add(ActionButton(label = name) { invokeUri(uri) })
                }
            }
        }
    }

    private fun invokeUri(uri: Uri) {
        if (context != null) {
            if (MailTo.isMailTo(uri)) {
                SMLWebViewClientExtensions.mailTo(context, uri, messageReference)
            } else {
                SMLWebViewClientExtensions.openUrl(context, uri)
            }
        }
    }
// todo polls
//
//    private fun addPollButtonFromSingleTarget(
//        potentialAction: JSONObject,
//        actionType: String,
//        targetMember: Any?,
//        buttons: MutableList<ActionButton?>,
//    ) {
//        if (targetMember is String && targetMember.startsWith("http")) {
//            val encodedTarget = Uri.encode(targetMember)
//            // todo not tested yet
//            if (actionType == "ChooseAction") {
//                val submitButton =
//                    ActionButton("Submit", null, "xsubmit:$encodedTarget?action=submit&vote={{user_vote}}")
//                buttons.add(submitButton)
//            } else if (actionType == "UpdateAction") {
//                val actionName = potentialAction.optString("name")
//                when (actionName) {
//                    "close" -> {
//                        run {
//                            val closeButton =
//                                ActionButton("Close", null, "xsubmit:$encodedTarget?action=close")
//                            buttons.add(closeButton)
//                        }
//                        run {
//                            val retractButton =
//                                ActionButton("Retract", null, "xsubmit:$encodedTarget?action=retract")
//                            buttons.add(retractButton)
//                        }
//                    }
//
//                    "retract" -> {
//                        val retractButton =
//                            ActionButton("Retract", null, "xsubmit:$encodedTarget?action=retract")
//                        buttons.add(retractButton)
//                    }
//                }
//            }
//        }
//        //        else {
//        // todo: Ignoring mailto in target for now
////        }
//    }

    private fun shouldMakeSharableAsFile(type: String): Boolean {
        return type == "Recipe" || type.endsWith("Reservation")
    }

    private fun shouldMakeSharableAsMail(type: String?): Boolean {
        return !type.equals("Foo") // Always return true.
        // todo: long term wise should do some type based filtering
    }

    private fun isPoll(type: String?): Boolean {
        return type != null && type == "SimplePoll"
    }

    private fun isEvent(type: String): Boolean {
        return type.endsWith("Event")
    }

    private fun hasStartAndEndDate(jsonObject: JSONObject): Boolean {
        val startTime = jsonObject.optString("startTime")
        val startDate = jsonObject.optString("startDate", startTime)
        val endTime = jsonObject.optString("endTime")
        val endDate = jsonObject.optString("endDate", endTime)
        return (startDate.isNotEmpty()) || (endDate.isNotEmpty())
    }


    private fun showToast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

class ActionButton(
    val label: String?,
    val icon: ImageVector? = null,
    val hideInOverflow: Boolean = false,
//    val nested: NestedButton? = null,
    val onClick: () -> Unit,
)

//class NestedButton(
//    val actionButtons: List<ActionButton>,
//    val sameLevel: Boolean = false)

