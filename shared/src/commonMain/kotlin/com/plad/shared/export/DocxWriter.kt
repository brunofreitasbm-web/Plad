package com.plad.shared.export

import com.plad.shared.model.Recording
import com.plad.shared.model.Report

/** DOCX mínimo (zip sem compressão com três arquivos XML); abre no Word e no Google Docs. */
class DocxWriter {
    fun write(rec: Recording, report: Report, includeTranscript: Boolean = false, segments: List<com.plad.shared.model.Segment> = emptyList()): ByteArray {
        val body = StringBuilder()
        for (line in MarkdownExporter.export(rec, report, includeTranscript, segments).lines()) {
            if (line.isBlank()) continue
            val h = Regex("^(#{1,6}) (.*)").matchEntire(line)
            val li = Regex("^\\s*- (.*)").matchEntire(line)
            when {
                h != null -> body.append(paragraph(h.groupValues[2], size = 36 - 4 * h.groupValues[1].length, bold = true))
                li != null -> body.append(paragraph("• " + li.groupValues[1], indent = 360))
                else -> body.append(paragraph(line))
            }
        }
        val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body</w:body></w:document>"
        return zipStored(
            "[Content_Types].xml" to ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"),
            "_rels/.rels" to ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"),
            "word/document.xml" to xml,
        )
    }

    private fun paragraph(text: String, size: Int = 22, bold: Boolean = false, indent: Int = 0): String {
        // "**x**" alterna o negrito dentro da linha
        val runs = text.split("**").mapIndexed { i, part ->
            val b = if (bold || i % 2 == 1) "<w:b/>" else ""
            "<w:r><w:rPr>$b<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">${part.xml()}</w:t></w:r>"
        }.joinToString("")
        return "<w:p><w:pPr><w:ind w:left=\"$indent\"/></w:pPr>$runs</w:p>"
    }

    private fun String.xml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

private val crcTable = IntArray(256) { n -> var c = n; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }; c }
private fun crc32(b: ByteArray): Int { var c = -1; for (x in b) c = crcTable[(c xor x.toInt()) and 0xFF] xor (c ushr 8); return c.inv() }

/** Zip sem compressão (método 0): o suficiente para um DOCX e sem depender de java.util.zip no código comum. */
internal fun zipStored(vararg files: Pair<String, String>): ByteArray {
    val out = ArrayList<Byte>()
    fun u16(v: Int) { out.add(v.toByte()); out.add((v shr 8).toByte()) }
    fun u32(v: Int) { u16(v and 0xFFFF); u16(v ushr 16) }
    val central = ArrayList<Triple<ByteArray, ByteArray, Pair<Int, Int>>>()   // nome, dados, (crc, deslocamento)
    for ((name, text) in files) {
        val n = name.encodeToByteArray(); val d = text.encodeToByteArray()
        central += Triple(n, d, crc32(d) to out.size)
        u32(0x04034b50); u16(20); u16(0x0800); u16(0); u16(0); u16(0x21)
        u32(crc32(d)); u32(d.size); u32(d.size); u16(n.size); u16(0)
        n.forEach { out.add(it) }; d.forEach { out.add(it) }
    }
    val start = out.size
    for ((n, d, meta) in central) {
        u32(0x02014b50); u16(20); u16(20); u16(0x0800); u16(0); u16(0); u16(0x21)
        u32(meta.first); u32(d.size); u32(d.size); u16(n.size); u16(0); u16(0); u16(0); u16(0); u32(0); u32(meta.second)
        n.forEach { out.add(it) }
    }
    val size = out.size - start
    u32(0x06054b50); u16(0); u16(0); u16(central.size); u16(central.size); u32(size); u32(start); u16(0)
    return out.toByteArray()
}
