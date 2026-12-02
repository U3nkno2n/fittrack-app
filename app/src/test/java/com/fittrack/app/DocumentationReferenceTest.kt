package com.fittrack.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The documentation must not point at files that do not exist.
 *
 * The README shows the icon and the screenshots of the app and links to the documents of the
 * docs folder. A reference to a file that was renamed or removed shows a broken image or a dead
 * link on the release page of the project, so every local reference is checked against the files
 * of the repository and every anchor against the headings of its document.
 */
class DocumentationReferenceTest {

    @Test
    fun everyLocalReferenceOfTheDocumentationExists() {
        val missing = documentationFiles().flatMap { document ->
            references(document).mapNotNull { reference ->
                val path = reference.substringBefore('#')
                if (path.isEmpty() || isRemote(path)) return@mapNotNull null
                val target = File(document.parentFile, path)
                if (target.isFile) null else "${document.name}: $reference"
            }
        }

        assertTrue("references without a file: $missing", missing.isEmpty())
    }

    @Test
    fun everyAnchorOfTheDocumentationExists() {
        val missing = documentationFiles().flatMap { document ->
            val anchors = anchors(document)
            val headings = headings(document)
            anchors.filterNot { anchor -> headings.contains(anchor) }.map { anchor ->
                "${document.name}: #$anchor"
            }
        }

        assertTrue("anchors without a heading: $missing", missing.isEmpty())
    }

    /** The README and every document of the docs folder. */
    private fun documentationFiles(): List<File> {
        val root = repositoryRoot()
        val readme = File(root, "README.md")
        val docs = File(root, "docs").listFiles { file -> file.isFile && file.name.endsWith(".md") }
        return listOf(readme) + (docs?.sortedBy { it.name } ?: emptyList())
    }

    /** The README above the module directory of the app. */
    private fun repositoryRoot(): File {
        var directory = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(directory, "README.md")
            if (candidate.isFile && File(directory, "docs").isDirectory) return directory
            val parent = directory.parentFile ?: break
            directory = parent
        }
        error("README.md was not found above ${System.getProperty("user.dir")}")
    }

    /** Every local reference of a document: the images, the links and the anchors. */
    private fun references(document: File): List<String> =
        document.readText().let { text ->
            val html = Regex("(?:src|href)=\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }
            val markdown = Regex("\\]\\(([^)]+)\\)").findAll(text).map { it.groupValues[1] }
            (html + markdown).toList()
        }

    private fun anchors(document: File): List<String> =
        references(document)
            .filter { it.startsWith("#") }
            .map { it.removePrefix("#") }
            .filter { it.isNotEmpty() }

    /** The headings of a document as the anchors that GitHub derives from them. */
    private fun headings(document: File): List<String> =
        document.readLines()
            .map { it.trim() }
            .filter { it.startsWith("#") }
            .map { it.trimStart('#').trim() }
            .map { heading ->
                heading.lowercase()
                    .replace(Regex("[^\\p{L}\\p{N} _-]"), "")
                    .replace(' ', '-')
            }

    private fun isRemote(path: String): Boolean =
        path.startsWith("http://") || path.startsWith("https://") || path.startsWith("mailto:")
}
