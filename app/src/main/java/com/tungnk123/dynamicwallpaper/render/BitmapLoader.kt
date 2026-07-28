package com.tungnk123.dynamicwallpaper.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Decodes wallpaper images down-sampled to the surface size (so a 12MP photo never
 * inflates a full-resolution bitmap into memory) and draws them centre-cropped to a
 * [Canvas].
 *
 * Keeps a small LRU of recently decoded bitmaps ([maxEntries]) so tilting back and forth
 * — and pre-fetching the next/previous image — never re-decodes from disk, which is what
 * made switching feel laggy. Thread-safe: the engine draws on one thread while a
 * background coroutine pre-warms neighbours. Drawing/transform lives in [WallpaperRenderer].
 */
class BitmapLoader(private val maxEntries: Int = 3) {

    private val lock = Any()

    private val cache = object : LinkedHashMap<String, Bitmap>(0, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean {
            val evict = size > maxEntries
            if (evict) eldest.value.takeIf { !it.isRecycled }?.recycle()
            return evict
        }
    }

    /** Decode [file] fitted to [targetW] x [targetH], serving from the LRU when possible. */
    fun load(file: File, targetW: Int, targetH: Int): Bitmap? {
        if (targetW <= 0 || targetH <= 0 || !file.exists()) return null
        val key = "${file.path}@${targetW}x$targetH"

        synchronized(lock) { cache[key]?.takeIf { !it.isRecycled }?.let { return it } }

        // Decode outside the lock so a slow decode never blocks the draw thread.
        val bitmap = decode(file, targetW, targetH) ?: return null
        synchronized(lock) { cache[key] = bitmap }
        return bitmap
    }

    fun clear() = synchronized(lock) {
        cache.values.forEach { it.takeIf { b -> !b.isRecycled }?.recycle() }
        cache.clear()
    }

    private fun decode(file: File, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
        }
        return BitmapFactory.decodeFile(file.path, opts)
    }

    private fun sampleSize(srcW: Int, srcH: Int, reqW: Int, reqH: Int): Int {
        var sample = 1
        val halfW = srcW / 2
        val halfH = srcH / 2
        while (halfW / sample >= reqW && halfH / sample >= reqH) {
            sample *= 2
        }
        return sample
    }
}
