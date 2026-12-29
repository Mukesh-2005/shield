package com.mukesh.shield

/** Shown the moment an app gets blocked - mix of motivational and funny, on purpose. Add more any time. */
object BlockedMessages {
    private val messages = listOf(
        "Future you says thanks for this one.",
        "This is the boring part that makes the rest easier.",
        "You set this limit on purpose. Past you had a point.",
        "Discipline is just remembering what you actually want.",
        "Plot twist: there's a whole world outside this app.",
        "Nice try. The app is napping until tomorrow.",
        "Error 404: scrolling privileges not found.",
        "This app has left the chat. See you later.",
        "Your thumb deserves a day off too.",
        "Congrats, you've unlocked: Go Outside Mode.",
        "The algorithm will survive without you for a few hours.",
        "Breaking news: you just won against the urge.",
        "That's a wrap for now. Go do something that lasts longer than a scroll.",
        "A few extra minutes of your life, right here, right now.",
        "You're stronger than the notification badge.",
        "Not today, app. Not today.",
    )

    fun random(): String = messages.random()
}
