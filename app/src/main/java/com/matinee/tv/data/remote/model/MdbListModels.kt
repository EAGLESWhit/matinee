package com.matinee.tv.data.remote.model

import com.google.gson.annotations.SerializedName

data class MdbListResponseDto(
    @SerializedName("title") val title: String? = null,
    @SerializedName("ratings") val ratings: List<MdbListRatingDto>? = null
)

data class MdbListRatingDto(
    @SerializedName("source") val source: String? = null,
    @SerializedName("value") val value: Double? = null,
    @SerializedName("score") val score: Double? = null
)
