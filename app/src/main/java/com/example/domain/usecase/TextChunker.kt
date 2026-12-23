package com.example.domain.usecase

data class SpeechChunk(
  val startOffset: Int,
  val endOffset: Int,
  val speakableText: String,
)

object TextChunker {

  private val markdownChars = charArrayOf('*', '`', '#', '~', '|')

  /**
   * Replaces noisy Markdown formatting characters commonly pasted from AI chats
   * with spaces of identical length so character offsets remain 1:1 aligned.
   */
  fun sanitizePreservingOffsets(input: String): String {
    if (input.isEmpty()) return input
    val chars = input.toCharArray()
    for (i in chars.indices) {
      if (chars[i] in markdownChars) {
        chars[i] = ' '
      }
    }
    return String(chars)
  }

  /**
   * Splits [rawText] starting from [startOffset] into low-latency chunks.
   * The initial chunk is capped smaller so the TTS engine starts speaking immediately.
   */
  fun chunkText(
    rawText: String,
    startOffset: Int = 0,
    cleanMarkdown: Boolean = true,
    firstChunkMaxLength: Int = 140,
    subsequentChunkMaxLength: Int = 360,
  ): List<SpeechChunk> {
    if (rawText.isEmpty()) return emptyList()
    val safeStart = startOffset.coerceIn(0, rawText.length)
    if (safeStart >= rawText.length) return emptyList()

    val processed = if (cleanMarkdown) sanitizePreservingOffsets(rawText) else rawText
    val chunks = mutableListOf<SpeechChunk>()
    var cursor = safeStart

    while (cursor < processed.length) {
      while (cursor < processed.length && processed[cursor].isWhitespace()) {
        cursor++
      }
      if (cursor >= processed.length) break

      val maxLen = if (chunks.isEmpty()) firstChunkMaxLength else subsequentChunkMaxLength
      val hardEnd = (cursor + maxLen).coerceAtMost(processed.length)

      val splitEnd =
        if (hardEnd == processed.length) {
          hardEnd
        } else {
          findNaturalBreak(processed, cursor, hardEnd)
        }

      val segment = processed.substring(cursor, splitEnd)
      if (segment.isNotBlank()) {
        chunks.add(
          SpeechChunk(
            startOffset = cursor,
            endOffset = splitEnd,
            speakableText = segment,
          )
        )
      }
      cursor = splitEnd
    }

    return chunks
  }

  private fun findNaturalBreak(text: String, start: Int, hardEnd: Int): Int {
    // 1. Prefer sentence endings or newlines
    for (i in hardEnd - 1 downTo start + 24) {
      val ch = text[i]
      if (ch == '.' || ch == '!' || ch == '?' || ch == '\n') {
        return i + 1
      }
    }
    // 2. Fallback to clause separators
    for (i in hardEnd - 1 downTo start + 24) {
      val ch = text[i]
      if (ch == ';' || ch == ':' || ch == ',') {
        return i + 1
      }
    }
    // 3. Fallback to whitespace boundary
    for (i in hardEnd - 1 downTo start + 1) {
      if (text[i].isWhitespace()) {
        return i + 1
      }
    }
    return hardEnd
  }

  /**
   * Snaps an arbitrary character index to the beginning of the enclosing word.
   */
  fun snapToWordStart(text: String, targetIndex: Int): Int {
    if (text.isEmpty()) return 0
    var idx = targetIndex.coerceIn(0, text.length - 1)
    if (idx == 0) return 0
    while (idx > 0 && !text[idx - 1].isWhitespace()) {
      idx--
    }
    while (idx < text.length && text[idx].isWhitespace()) {
      idx++
    }
    return idx.coerceIn(0, text.length)
  }
}
