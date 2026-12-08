package io.github.leand12.grocy.images

import kotlinx.serialization.Serializable

@Serializable
data class ImageDto(val id: String, val contentType: String, val byteSize: Int, val width: Int, val height: Int)
