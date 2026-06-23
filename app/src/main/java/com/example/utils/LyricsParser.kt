package com.example.utils

data class LyricLine(
    val timeMs: Long,
    val text: String
)

object LyricsParser {
    /**
     * Parses standard .lrc format lyrics.
     * Example line: [00:12.34] Hello world
     */
    fun parseLrc(lrcContent: String): List<LyricLine> {
        val lines = lrcContent.lines()
        val lyricLines = mutableListOf<LyricLine>()
        
        // Match [mm:ss.xx] or [mm:ss.xxx]
        val timeRegex = Regex("\\[(\\d{2,}):(\\d{2})(?:\\.(\\d{2,3}))?]")
        
        for (line in lines) {
            val matches = timeRegex.findAll(line)
            val text = line.replace(timeRegex, "").trim()
            
            for (match in matches) {
                try {
                    val m = match.groupValues[1].toLong()
                    val s = match.groupValues[2].toLong()
                    val msStr = match.groupValues[3]
                    // If ms is 2 digits, it's centiseconds (x10). If 3, it's milliseconds.
                    val ms = if (msStr.isNotEmpty()) {
                        if (msStr.length == 2) msStr.toLong() * 10 else msStr.toLong()
                    } else 0L
                    
                    val timeMs = (m * 60 * 1000) + (s * 1000) + ms
                    if (text.isNotEmpty()) {
                        lyricLines.add(LyricLine(timeMs, text))
                    }
                } catch (e: Exception) {
                    // Ignore malformed lines
                }
            }
        }
        
        return lyricLines.sortedBy { it.timeMs }
    }
}
