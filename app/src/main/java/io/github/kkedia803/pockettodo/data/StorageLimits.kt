package io.github.kkedia803.pockettodo.data

import java.io.File

internal object StorageLimits {
    const val MAX_FILE_MIB = 500
    const val MAX_FILE_BYTES = MAX_FILE_MIB * 1024L * 1024
    private const val FREE_SPACE_RESERVE = 32L * 1024 * 1024

    fun hasSpace(directory: File, bytes: Long): Boolean =
        bytes <= directory.usableSpace - FREE_SPACE_RESERVE
}
