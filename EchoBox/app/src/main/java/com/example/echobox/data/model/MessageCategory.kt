package com.example.echobox.data.model

object MessageCategory {
    const val ALL = "All"
    const val PERSONAL = "Personal"
    const val WORK = "Work"
    const val GOALS = "Goals"
    const val MEMORIES = "Memories"
    const val GIFTS = "Gifts"

    val categories = listOf(
        PERSONAL,
        WORK,
        GOALS,
        MEMORIES,
        GIFTS
    )

    val filterCategories = listOf(
        ALL,
        PERSONAL,
        WORK,
        GOALS,
        MEMORIES,
        GIFTS
    )
}
