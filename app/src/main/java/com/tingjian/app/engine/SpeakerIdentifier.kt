package com.tingjian.app.engine

import android.content.res.AssetManager
import android.util.Log
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.tingjian.app.data.AppPreferences
import com.tingjian.app.data.SavedVoiceProfile
import com.tingjian.app.data.SpeakerIdentity
import kotlin.math.sqrt

/**
 * Offline speaker voiceprint identification and multi-speaker online clustering
 * powered by 3D-Speaker CAM++ (campplus_zh.onnx).
 *
 * Hierarchy:
 * 1. Enrolled Mom voiceprint -> always [SpeakerIdentity.SELF] ("我自己", Blue, right-aligned).
 * 2. Enrolled Family voiceprints (e.g., 儿子, 女儿, 老伴 — works both live AND over iPhone WeChat speakerphone!)
 *    -> always gets their fixed real name & distinct color!
 * 3. Unenrolled speakers -> automatically clustered into distinct color-coded speakers (对方 1, 对方 2, 对方 3...).
 */
class SpeakerIdentifier(
    private val prefs: AppPreferences
) {
    private var extractor: SpeakerEmbeddingExtractor? = null
    private val lock = Any()

    private var momCentroid: FloatArray? = null
    private var momSampleCount: Int = 0

    private data class NamedSpeaker(
        val id: String,
        var name: String,
        val colorIndex: Int,
        var centroid: FloatArray,
        var sampleCount: Int
    )

    private val savedFamily = mutableListOf<NamedSpeaker>()

    private data class SessionSpeaker(
        val id: String,
        var displayName: String,
        val colorIndex: Int,
        var centroid: FloatArray,
        var sampleCount: Int
    )

    private val sessionSpeakers = mutableListOf<SessionSpeaker>()
    private val customNames = mutableMapOf<String, String>()

    fun initialize(assetManager: AssetManager) {
        synchronized(lock) {
            if (extractor != null) return
            try {
                val config = SpeakerEmbeddingExtractorConfig(
                    model = "models/speaker/campplus_zh.onnx",
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
                extractor = SpeakerEmbeddingExtractor(
                    assetManager = assetManager,
                    config = config
                )
                momCentroid = prefs.loadMomEmbedding()?.let { normalize(it) }
                momSampleCount = if (momCentroid != null) 3 else 0

                savedFamily.clear()
                prefs.loadFamilyVoiceProfiles().forEach { p ->
                    savedFamily.add(
                        NamedSpeaker(
                            id = p.id,
                            name = p.name,
                            colorIndex = p.colorIndex,
                            centroid = normalize(p.embedding),
                            sampleCount = 3
                        )
                    )
                }
                Log.i(
                    TAG,
                    "SpeakerEmbeddingExtractor initialized, dim=${extractor?.dim()}, hasMom=${momCentroid != null}, familyCount=${savedFamily.size}"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to init SpeakerEmbeddingExtractor", e)
            }
        }
    }

    fun isReady(): Boolean = synchronized(lock) { extractor != null }

    fun hasMomVoiceprint(): Boolean = synchronized(lock) { momCentroid != null }

    fun resetSessionSpeakers() {
        synchronized(lock) {
            sessionSpeakers.clear()
        }
    }

    fun renameSpeaker(speakerId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        synchronized(lock) {
            customNames[speakerId] = trimmed
            sessionSpeakers.find { it.id == speakerId }?.displayName = trimmed
            savedFamily.find { it.id == speakerId }?.let { fam ->
                fam.name = trimmed
                prefs.saveFamilyVoiceProfile(
                    SavedVoiceProfile(fam.id, fam.name, fam.colorIndex, fam.centroid)
                )
            }
        }
    }

    fun clearMomVoiceprint() {
        synchronized(lock) {
            momCentroid = null
            momSampleCount = 0
            prefs.clearMomEmbedding()
        }
    }

    fun removeFamilyVoiceprint(profileId: String) {
        synchronized(lock) {
            savedFamily.removeAll { it.id == profileId }
            prefs.removeFamilyVoiceProfile(profileId)
        }
    }

    /**
     * Extract an L2-normalized voiceprint embedding from 16kHz PCM float samples.
     * Filters out low-energy silence frames so ambient noise doesn't corrupt the voiceprint.
     */
    fun extractEmbedding(samples: FloatArray, sampleRate: Int = 16000): FloatArray? {
        val voiced = extractActiveSpeech(samples, sampleRate)
        if (voiced.size < (sampleRate * 0.55f).toInt()) return null

        return synchronized(lock) {
            val ext = extractor ?: return null
            val stream = ext.createStream()
            try {
                stream.acceptWaveform(voiced, sampleRate)
                stream.inputFinished()
                if (!ext.isReady(stream)) return null
                val raw = ext.compute(stream)
                if (raw.isEmpty()) null else normalize(raw)
            } catch (e: Exception) {
                Log.e(TAG, "extractEmbedding failed", e)
                null
            } finally {
                stream.release()
            }
        }
    }

    /**
     * Enrolls Mom's voiceprint from a clean recording (typically 5–6 seconds).
     */
    fun enrollMomFromAudio(samples: FloatArray, sampleRate: Int = 16000): Boolean {
        val emb = extractEmbedding(samples, sampleRate) ?: return false
        synchronized(lock) {
            momCentroid = emb
            momSampleCount = 3
            prefs.saveMomEmbedding(emb)
            sessionSpeakers.removeAll { cosineSimilarity(it.centroid, emb) >= prefs.momThreshold.value }
        }
        return true
    }

    /**
     * Enrolls a named family member (e.g., 儿子 / 女儿 / 老伴) from a 5–6 second recording.
     */
    fun enrollFamilyMemberFromAudio(name: String, samples: FloatArray, sampleRate: Int = 16000): SpeakerIdentity? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return null
        val emb = extractEmbedding(samples, sampleRate) ?: return null
        return learnFamilyMemberFromEmbedding(cleanName, emb, speakerIdToRemove = null)
    }

    /**
     * Promotes an existing utterance's embedding as Mom's voice (or refines Mom's voiceprint).
     */
    fun learnMomFromEmbedding(embedding: FloatArray, speakerIdToRemove: String? = null) {
        val norm = normalize(embedding)
        synchronized(lock) {
            val current = momCentroid
            momCentroid = if (current == null || current.size != norm.size) {
                momSampleCount = 2
                norm
            } else {
                val weight = momSampleCount.coerceAtMost(8)
                val merged = FloatArray(norm.size) { i ->
                    (current[i] * weight + norm[i]) / (weight + 1)
                }
                momSampleCount = weight + 1
                normalize(merged)
            }
            momCentroid?.let { prefs.saveMomEmbedding(it) }
            if (speakerIdToRemove != null && speakerIdToRemove != SpeakerIdentity.ID_SELF) {
                sessionSpeakers.removeAll { it.id == speakerIdToRemove }
            }
        }
    }

    /**
     * Saves or refines a named family member's voiceprint (works great even when learned directly
     * from a message spoken over Mom's iPhone WeChat video speakerphone!).
     */
    fun learnFamilyMemberFromEmbedding(
        name: String,
        embedding: FloatArray,
        speakerIdToRemove: String? = null
    ): SpeakerIdentity {
        val cleanName = name.trim()
        val norm = normalize(embedding)
        synchronized(lock) {
            val existing = savedFamily.find { it.name == cleanName }
            val resultSpeaker = if (existing != null && existing.centroid.size == norm.size) {
                val w = existing.sampleCount.coerceAtMost(8)
                val merged = FloatArray(norm.size) { i ->
                    (existing.centroid[i] * w + norm[i]) / (w + 1)
                }
                existing.centroid = normalize(merged)
                existing.sampleCount = w + 1
                prefs.saveFamilyVoiceProfile(
                    SavedVoiceProfile(existing.id, existing.name, existing.colorIndex, existing.centroid)
                )
                SpeakerIdentity(existing.id, existing.name, isSelf = false, colorIndex = existing.colorIndex)
            } else {
                val nextColor = nextAvailableColorIndex()
                val id = "family_${System.currentTimeMillis()}"
                val added = NamedSpeaker(
                    id = id,
                    name = cleanName,
                    colorIndex = nextColor,
                    centroid = norm,
                    sampleCount = 2
                )
                savedFamily.add(added)
                prefs.saveFamilyVoiceProfile(
                    SavedVoiceProfile(added.id, added.name, added.colorIndex, added.centroid)
                )
                SpeakerIdentity(added.id, added.name, isSelf = false, colorIndex = added.colorIndex)
            }

            if (speakerIdToRemove != null && speakerIdToRemove != SpeakerIdentity.ID_SELF) {
                sessionSpeakers.removeAll { it.id == speakerIdToRemove }
            }
            return resultSpeaker
        }
    }

    private fun nextAvailableColorIndex(): Int {
        val used = savedFamily.map { it.colorIndex }.toSet()
        for (c in 1..5) {
            if (c !in used) return c
        }
        return (savedFamily.size % 5) + 1
    }

    data class IdentificationResult(
        val speaker: SpeakerIdentity,
        val embedding: FloatArray?,
        val momSimilarity: Float
    )

    fun identify(
        samples: FloatArray,
        sampleRate: Int = 16000,
        updateClusters: Boolean = true,
        fallbackSpeaker: SpeakerIdentity = SpeakerIdentity.OTHER_DEFAULT
    ): IdentificationResult {
        val emb = extractEmbedding(samples, sampleRate)
            ?: return IdentificationResult(fallbackSpeaker, null, 0f)

        synchronized(lock) {
            // 1. Check Mom (Self)
            val mom = momCentroid
            val momSim = if (mom != null && mom.size == emb.size) {
                cosineSimilarity(mom, emb)
            } else {
                0f
            }

            // 2. Check Saved Family Members
            var bestFamily: NamedSpeaker? = null
            var bestFamilySim = -1f
            for (fam in savedFamily) {
                if (fam.centroid.size == emb.size) {
                    val sim = cosineSimilarity(fam.centroid, emb)
                    if (sim > bestFamilySim) {
                        bestFamilySim = sim
                        bestFamily = fam
                    }
                }
            }

            val momThreshold = prefs.momThreshold.value
            val familyThreshold = 0.40f

            // Pick whichever enrolled voice matches best above threshold
            if (mom != null && momSim >= momThreshold && momSim >= bestFamilySim) {
                return IdentificationResult(
                    speaker = SpeakerIdentity(
                        id = SpeakerIdentity.ID_SELF,
                        displayName = customNames[SpeakerIdentity.ID_SELF] ?: "我自己",
                        isSelf = true,
                        colorIndex = 0
                    ),
                    embedding = emb,
                    momSimilarity = momSim
                )
            }

            if (bestFamily != null && bestFamilySim >= familyThreshold) {
                return IdentificationResult(
                    speaker = SpeakerIdentity(
                        id = bestFamily.id,
                        displayName = bestFamily.name,
                        isSelf = false,
                        colorIndex = bestFamily.colorIndex
                    ),
                    embedding = emb,
                    momSimilarity = momSim
                )
            }

            // 3. Online clustering among unenrolled speakers in the current conversation
            var bestSpeaker: SessionSpeaker? = null
            var bestSim = -1f
            for (sp in sessionSpeakers) {
                if (sp.centroid.size == emb.size) {
                    val sim = cosineSimilarity(sp.centroid, emb)
                    if (sim > bestSim) {
                        bestSim = sim
                        bestSpeaker = sp
                    }
                }
            }

            val clusterThreshold = 0.38f
            if (bestSpeaker != null && bestSim >= clusterThreshold) {
                if (updateClusters) {
                    val w = bestSpeaker.sampleCount.coerceAtMost(10)
                    val updated = FloatArray(emb.size) { i ->
                        (bestSpeaker.centroid[i] * w + emb[i]) / (w + 1)
                    }
                    bestSpeaker.centroid = normalize(updated)
                    bestSpeaker.sampleCount = w + 1
                }
                return IdentificationResult(
                    speaker = SpeakerIdentity(
                        id = bestSpeaker.id,
                        displayName = bestSpeaker.displayName,
                        isSelf = false,
                        colorIndex = bestSpeaker.colorIndex
                    ),
                    embedding = emb,
                    momSimilarity = momSim
                )
            }

            if (sessionSpeakers.size < MAX_OTHER_SPEAKERS && updateClusters) {
                val idx = sessionSpeakers.size + 1
                val id = "speaker_$idx"
                val name = customNames[id] ?: "对方 $idx"
                // Avoid colliding color with enrolled family members when possible
                val colorOffset = (savedFamily.size + idx - 1) % 5 + 1
                val newSpeaker = SessionSpeaker(
                    id = id,
                    displayName = name,
                    colorIndex = colorOffset,
                    centroid = emb,
                    sampleCount = 1
                )
                sessionSpeakers.add(newSpeaker)
                return IdentificationResult(
                    speaker = SpeakerIdentity(
                        id = id,
                        displayName = name,
                        isSelf = false,
                        colorIndex = colorOffset
                    ),
                    embedding = emb,
                    momSimilarity = momSim
                )
            }

            if (bestSpeaker != null) {
                return IdentificationResult(
                    speaker = SpeakerIdentity(
                        id = bestSpeaker.id,
                        displayName = bestSpeaker.displayName,
                        isSelf = false,
                        colorIndex = bestSpeaker.colorIndex
                    ),
                    embedding = emb,
                    momSimilarity = momSim
                )
            }

            return IdentificationResult(
                speaker = fallbackSpeaker,
                embedding = emb,
                momSimilarity = momSim
            )
        }
    }

    fun release() {
        synchronized(lock) {
            extractor?.release()
            extractor = null
        }
    }

    private fun extractActiveSpeech(samples: FloatArray, sampleRate: Int): FloatArray {
        val frameSize = (sampleRate * 0.03f).toInt().coerceAtLeast(160)
        if (samples.size <= frameSize) return samples

        val numFrames = samples.size / frameSize
        val frameRms = FloatArray(numFrames)
        var maxRms = 0f
        for (f in 0 until numFrames) {
            var sumSq = 0.0
            val start = f * frameSize
            for (i in start until start + frameSize) {
                val v = samples[i].toDouble()
                sumSq += v * v
            }
            val rms = sqrt(sumSq / frameSize).toFloat()
            frameRms[f] = rms
            if (rms > maxRms) maxRms = rms
        }

        if (maxRms < 0.004f) return FloatArray(0)

        val energyFloor = (maxRms * 0.12f).coerceAtLeast(0.006f)
        val keptFrames = ArrayList<Int>(numFrames)
        for (f in 0 until numFrames) {
            if (frameRms[f] >= energyFloor) {
                keptFrames.add(f)
            }
        }
        if (keptFrames.isEmpty()) return FloatArray(0)

        val maxFrames = (6.0f / 0.03f).toInt()
        val selected = if (keptFrames.size > maxFrames) {
            keptFrames.subList(keptFrames.size - maxFrames, keptFrames.size)
        } else {
            keptFrames
        }

        val out = FloatArray(selected.size * frameSize)
        var dst = 0
        for (f in selected) {
            System.arraycopy(samples, f * frameSize, out, dst, frameSize)
            dst += frameSize
        }
        return out
    }

    private fun normalize(v: FloatArray): FloatArray {
        var normSq = 0.0
        for (x in v) normSq += x.toDouble() * x.toDouble()
        val norm = sqrt(normSq).toFloat()
        if (norm < 1e-8f) return v
        return FloatArray(v.size) { v[it] / norm }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        for (i in a.indices) {
            dot += a[i].toDouble() * b[i].toDouble()
        }
        return dot.toFloat()
    }

    companion object {
        private const val TAG = "SpeakerIdentifier"
        private const val MAX_OTHER_SPEAKERS = 6
    }
}
