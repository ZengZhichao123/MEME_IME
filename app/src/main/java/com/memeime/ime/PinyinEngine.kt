package com.memeime.ime

import android.content.Context

class PinyinEngine(context: Context) {

    private val pinyinDict: Map<String, List<WordEntry>> = loadDictionary(context)

    fun getCandidates(pinyinInput: String, limit: Int = 20): List<String> {
        if (pinyinInput.isEmpty()) return emptyList()

        val normalized = pinyinInput.lowercase()
            .filter { it in 'a'..'z' }

        if (normalized.isEmpty()) return emptyList()

        val results = linkedSetOf<String>()

        // 1. Exact match
        pinyinDict[normalized]
            ?.sortedByDescending { it.frequency }
            ?.mapTo(results) { it.word }

        // 2. Prefix match
        if (results.size < limit) {
            pinyinDict.entries
                .filter { it.key.startsWith(normalized) && it.key != normalized }
                .flatMap { it.value }
                .sortedByDescending { it.frequency }
                .mapTo(results) { it.word }
        }

        return results.take(limit)
    }

    data class WordEntry(val word: String, val pinyin: String, val frequency: Int)

    private fun loadDictionary(context: Context): Map<String, List<WordEntry>> {
        val map = mutableMapOf<String, MutableList<WordEntry>>()
        context.assets.open("pinyin_dict.txt").bufferedReader().use { reader ->
            reader.lineSequence()
                .filter { it.isNotBlank() }
                .forEach { line ->
                    val parts = line.trim().split("\t")
                    if (parts.size == 3) {
                        val pinyin = parts[0]
                        val word = parts[1]
                        val freq = parts[2].toIntOrNull() ?: 1
                        map.getOrPut(pinyin) { mutableListOf() }
                            .add(WordEntry(word, pinyin, freq))
                    }
                }
        }
        return map
    }
}
