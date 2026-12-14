package com.kadenzo.session

import com.kadenzo.s

import com.kadenzo.R


/** Une phrase à dire, avec son intensité : `intense` = parlée plus vite et plus fort (efforts), sinon calme. */
data class Phrase(val text: String, val intense: Boolean)

/** Énergie de la voix de l'entraîneur : vitesse de parole pendant les efforts. */
enum class SoundEnergy(val label: String, val speed: Float) {
    Calm(s(R.string.calm), 1.0f),
    Dynamic(s(R.string.dynamic), 1.12f),
    Explosive("Explosive", 1.25f),
}

/**
 * Le texte de l'entraîneur : phrases courtes, punchy, avec des points d'exclamation.
 * Centralisé ici pour que ce qui est préparé à l'avance soit exactement ce qui est dit pendant la séance.
 */
object CoachScript {
    val thirty = Phrase(s(R.string.thirty_seconds_hang_in_there), true)
    val ten = Phrase(s(R.string.ten_seconds_come_on_come), true)
    val countdown = Phrase(s(R.string.three_two_one_go), true)
    val restSoon = Phrase(s(R.string.get_ready_the_effort_is), false)
    val hrHigh = Phrase(s(R.string.your_heart_rate_is_high), false)
    val finished = Phrase(s(R.string.well_done_great_workout_you), true)
    val aborted = Phrase(s(R.string.workout_stopped_see_you_next), false)
    val onTarget = Phrase(s(R.string.right_on_target_you_are), true)
    val warmup = Phrase(s(R.string.warm_up_build_up_gently), false)
    val enduranceStart = Phrase(s(R.string.easy_workout_today_pedal_comfortably), false)
    val endurance = Phrase(s(R.string.new_block_same_comfortable_pace), false)
    val cooldown = Phrase(s(R.string.cool_down_well_done_slow), false)
    val rampStart = Phrase(s(R.string.ramp_start_phrase), false)
    val rowRateHigh = Phrase(s(R.string.row_say_high), false)
    val rowRateLow = Phrase(s(R.string.row_say_low), false)

    val pool = listOf(
        Phrase(s(R.string.come_on_come_on_come), true),
        Phrase(s(R.string.push_you_have_more_in), true),
        Phrase(s(R.string.that_s_it_keep_going), true),
        Phrase(s(R.string.power_power_you_are_a), true),
        Phrase(s(R.string.every_turn_counts_go), true),
        Phrase(s(R.string.breathe_stay_steady_hang_in), true),
    )

    fun work(k: Int, n: Int, watts: Int, cadence: Int) = Phrase(
        if (k == n) s(R.string.last_interval_give_everything_you, watts, cadence)
        else s(R.string.here_we_go_interval_of, k, n, watts, cadence),
        true,
    )

    fun rest(nextWatts: Int) = Phrase(s(R.string.well_done_breathe_recover_next, nextWatts), false)

    /** Toutes les phrases fixes (hors annonces de palier, qui dépendent des watts). */
    fun fixed(): List<Phrase> =
        listOf(thirty, ten, countdown, restSoon, hrHigh, finished, aborted, onTarget, warmup, cooldown, rampStart, rowRateHigh, rowRateLow) + pool
}
