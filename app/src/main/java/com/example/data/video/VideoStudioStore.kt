package com.example.data.video

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local-only storage for AI Video Studio projects, generated MP4/audio files,
 * and an optional user-provided Hugging Face token encrypted with Android Keystore AES/GCM.
 * Does NOT touch Firebase, Firestore, or any cloud database.
 */
object VideoStudioStore {

    private const val PREFS_NAME = "lamma_video_studio_prefs"
    private const val KEY_HF_TOKEN_ENC = "hf_token_enc"
    private const val KEYSTORE_ALIAS = "lamma_video_studio_hf_key"
    private const val KEY_CUSTOM_SPACE_URL = "custom_provider_url"
    private const val PROJECTS_FILE_NAME = "projects.json"

    /**
     * Lives inside `filesDir/social_studio/video_studio/` so existing FileProvider rules
     * (`social_studio/`) allow secure sharing with zero Manifest/XML modifications.
     */
    fun mediaDir(context: Context): File =
        File(File(context.filesDir, "social_studio"), "video_studio").apply { mkdirs() }

    private fun projectsFile(context: Context): File =
        File(mediaDir(context), PROJECTS_FILE_NAME)

    fun loadProjects(context: Context): List<VideoStudioProject> = runCatching {
        val file = projectsFile(context)
        if (!file.exists()) return@runCatching emptyList()
        val arr = JSONArray(file.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                parseProject(arr.optJSONObject(i) ?: continue)?.let { add(it) }
            }
        }.sortedByDescending { it.updatedAtMs }
    }.getOrDefault(emptyList())

    fun saveProject(context: Context, project: VideoStudioProject): List<VideoStudioProject> {
        val updated = loadProjects(context).toMutableList()
        updated.removeAll { it.id == project.id }
        val stamped = project.copy(updatedAtMs = System.currentTimeMillis())
        updated.add(0, stamped)
        persistProjects(context, updated)
        return updated
    }

    fun deleteProject(context: Context, projectId: String): List<VideoStudioProject> {
        val current = loadProjects(context)
        val removed = current.firstOrNull { it.id == projectId }
        // Clean up app-owned media files belonging strictly to video_studio/
        removed?.let { proj ->
            val allowedRoot = mediaDir(context).canonicalPath + File.separator
            listOf(proj.rawVideoPath, proj.voiceAudioPath, proj.finalMuxedVideoPath)
                .filter { it.isNotBlank() }
                .forEach { path ->
                    runCatching {
                        val f = File(path).canonicalFile
                        if (f.path.startsWith(allowedRoot)) f.delete()
                    }
                }
        }
        val remaining = current.filterNot { it.id == projectId }
        persistProjects(context, remaining)
        return remaining
    }

    private fun persistProjects(context: Context, list: List<VideoStudioProject>) {
        val arr = JSONArray()
        list.forEach { arr.put(serializeProject(it)) }
        projectsFile(context).writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun saveCustomProviderUrl(context: Context, url: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_SPACE_URL, url.trim()).apply()
    }

    fun loadCustomProviderUrl(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_SPACE_URL, "").orEmpty()

    fun saveOptionalHfToken(context: Context, plainToken: String): Result<Unit> = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = plainToken.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_HF_TOKEN_ENC).apply()
            return@runCatching
        }
        val enc = encryptWithKeystore(trimmed)
        prefs.edit().putString(KEY_HF_TOKEN_ENC, enc).apply()
    }

    fun loadOptionalHfToken(context: Context): String? = runCatching {
        val enc = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HF_TOKEN_ENC, null) ?: return@runCatching null
        decryptWithKeystore(enc)
    }.getOrNull()

    fun hasHfToken(context: Context): Boolean = !loadOptionalHfToken(context).isNullOrBlank()

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encryptWithKeystore(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(payload: String): String? {
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    internal fun serializeProject(p: VideoStudioProject): JSONObject {
        val scenesArr = JSONArray()
        p.scenes.forEach { s ->
            scenesArr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("titleAr", s.titleAr)
                    .put("text", s.text)
                    .put("startOffsetSec", s.startOffsetSec.toDouble())
            )
        }
        return JSONObject()
            .put("id", p.id)
            .put("title", p.title)
            .put("prompt", p.prompt)
            .put("negativePrompt", p.negativePrompt)
            .put("width", p.width)
            .put("height", p.height)
            .put("durationSeconds", p.durationSeconds.toDouble())
            .put("videoProviderId", p.videoProviderId)
            .put("videoEngineLabel", p.videoEngineLabel)
            .put("rawVideoPath", p.rawVideoPath)
            .put("voiceAudioPath", p.voiceAudioPath)
            .put("finalMuxedVideoPath", p.finalMuxedVideoPath)
            .put("audioEngineLabel", p.audioEngineLabel)
            .put("selectedVoiceId", p.selectedVoiceId)
            .put("speechRatePercent", p.speechRatePercent)
            .put("pitchHz", p.pitchHz)
            .put("scenes", scenesArr)
            .put("createdAtMs", p.createdAtMs)
            .put("updatedAtMs", p.updatedAtMs)
            .put("stylePresetId", p.stylePresetId)
            .put("characterNote", p.characterNote)
            .put("actualWidth", p.actualWidth)
            .put("actualHeight", p.actualHeight)
            .put("actualDurationSec", p.actualDurationSec.toDouble())
            .put("durationModeId", p.durationModeId)
    }

    internal fun parseProject(obj: JSONObject): VideoStudioProject? = runCatching {
        val id = obj.optString("id", "").ifBlank { return null }
        val scenesArr = obj.optJSONArray("scenes") ?: JSONArray()
        val scenes = buildList {
            for (i in 0 until scenesArr.length()) {
                val s = scenesArr.optJSONObject(i) ?: continue
                add(
                    AudioSceneSegment(
                        id = s.optString("id", "sc_$i"),
                        titleAr = s.optString("titleAr", "المشهد ${i + 1}"),
                        text = s.optString("text", ""),
                        startOffsetSec = s.optDouble("startOffsetSec", 0.0).toFloat(),
                    )
                )
            }
        }.ifEmpty { listOf(AudioSceneSegment()) }

        VideoStudioProject(
            id = id,
            title = obj.optString("title", "مشروع فيديو بدون عنوان"),
            prompt = obj.optString("prompt", ""),
            negativePrompt = obj.optString("negativePrompt", VideoGenRequest.DEFAULT_NEGATIVE_PROMPT),
            width = obj.optInt("width", 704),
            height = obj.optInt("height", 512),
            durationSeconds = obj.optDouble("durationSeconds", 2.0).toFloat(),
            videoProviderId = obj.optString("videoProviderId", LtxDistilledZeroGpuProvider.PROVIDER_ID),
            videoEngineLabel = obj.optString("videoEngineLabel", ""),
            rawVideoPath = obj.optString("rawVideoPath", ""),
            voiceAudioPath = obj.optString("voiceAudioPath", ""),
            finalMuxedVideoPath = obj.optString("finalMuxedVideoPath", ""),
            audioEngineLabel = obj.optString("audioEngineLabel", ""),
            selectedVoiceId = obj.optString("selectedVoiceId", ArabicMsaVoices.DEFAULT_MALE.id),
            speechRatePercent = obj.optInt("speechRatePercent", 0),
            pitchHz = obj.optInt("pitchHz", 0),
            scenes = scenes,
            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
            stylePresetId = obj.optString("stylePresetId", VideoStylePreset.CINEMATIC.id),
            characterNote = obj.optString("characterNote", ""),
            actualWidth = obj.optInt("actualWidth", 0),
            actualHeight = obj.optInt("actualHeight", 0),
            actualDurationSec = obj.optDouble("actualDurationSec", 0.0).toFloat(),
            durationModeId = obj.optString("durationModeId", DurationMode.AUTO_SMART.id),
        )
    }.getOrNull()
}
