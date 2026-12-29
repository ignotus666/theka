package dev.daryl.folio.data

import java.io.File

data class FileItem(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val childCount: Int,
    val category: FileCategory,
) {
    val path: String get() = file.absolutePath
    val isHidden: Boolean get() = name.startsWith(".")

    companion object {
        fun from(file: File, countChildren: Boolean = true): FileItem {
            val dir = file.isDirectory
            return FileItem(
                file = file,
                name = file.name,
                isDirectory = dir,
                size = if (dir) 0L else file.length(),
                lastModified = file.lastModified(),
                childCount = if (dir && countChildren) (file.list()?.size ?: 0) else -1,
                category = FileTypes.category(file, dir),
            )
        }
    }
}

enum class SortBy { NAME, DATE, SIZE, TYPE }

data class SortOrder(val by: SortBy = SortBy.NAME, val ascending: Boolean = true)

fun List<FileItem>.sortedWith(order: SortOrder): List<FileItem> {
    val cmp: Comparator<FileItem> = when (order.by) {
        SortBy.NAME -> compareBy(NaturalOrder) { it.name }
        SortBy.DATE -> compareBy<FileItem> { it.lastModified }.thenBy(NaturalOrder) { it.name }
        SortBy.SIZE -> compareBy<FileItem> { if (it.isDirectory) it.childCount.toLong() else it.size }
            .thenBy(NaturalOrder) { it.name }
        SortBy.TYPE -> compareBy<FileItem> { FileTypes.extension(it.name) }.thenBy(NaturalOrder) { it.name }
    }
    val directional = if (order.ascending) cmp else cmp.reversed()
    // Folders always on top
    return sortedWith(compareBy<FileItem> { !it.isDirectory }.then(directional))
}

/** Case-insensitive "natural" ordering so that file2 < file10. */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = i
                val sj = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
