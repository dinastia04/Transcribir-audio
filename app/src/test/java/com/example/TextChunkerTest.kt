package com.example

import com.example.domain.usecase.TextChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextChunkerTest {

  @Test
  fun sanitizePreservingOffsets_keepsExactLength() {
    val input = "## **Resumen:** Usa `TextToSpeech` ~ahora~ | listo"
    val sanitized = TextChunker.sanitizePreservingOffsets(input)
    assertEquals(input.length, sanitized.length)
    assertTrue(!sanitized.contains('*'))
    assertTrue(!sanitized.contains('#'))
    assertTrue(!sanitized.contains('`'))
  }

  @Test
  fun chunkText_keepsFirstChunkCompactAndPreservesOffsets() {
    val paragraph =
      "La tecnología nos acerca a un mundo de posibilidades infinitas. " +
        "Cada día surgen nuevas herramientas diseñadas para mejorar nuestra productividad " +
        "y permitirnos escuchar información compleja de manera natural y sin demoras."
    val chunks = TextChunker.chunkText(paragraph, startOffset = 0, firstChunkMaxLength = 90)
    assertTrue(chunks.size >= 2)
    assertTrue(chunks.first().speakableText.length <= 90)
    chunks.forEach { chunk ->
      assertEquals(
        chunk.speakableText,
        paragraph.substring(chunk.startOffset, chunk.endOffset),
      )
    }
  }

  @Test
  fun snapToWordStart_alignsToBeginningOfWord() {
    val text = "Hola mundo increíble de voz"
    val snapped = TextChunker.snapToWordStart(text, targetIndex = 8)
    assertEquals(5, snapped)
    assertTrue(text.substring(snapped).startsWith("mundo"))
  }
}
