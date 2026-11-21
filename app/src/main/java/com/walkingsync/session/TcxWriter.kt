package com.walkingsync.session

import java.time.temporal.ChronoUnit

/** Génère un fichier TCX (sans GPS) que Strava accepte pour une activité sur tapis. */
object TcxWriter {
    fun write(s: Summary): String {
        val startIso = s.start.truncatedTo(ChronoUnit.SECONDS).toString()
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2">""").append('\n')
        sb.append("<Activities><Activity Sport=\"Other\"><Id>").append(startIso).append("</Id>")
        sb.append("<Lap StartTime=\"").append(startIso).append("\">")
        sb.append("<TotalTimeSeconds>").append(s.durationS).append("</TotalTimeSeconds>")
        sb.append("<DistanceMeters>").append("%.1f".format(java.util.Locale.US, s.distanceM)).append("</DistanceMeters>")
        sb.append("<Calories>").append(s.kcal).append("</Calories>")
        s.avgHr?.let { sb.append("<AverageHeartRateBpm><Value>").append(it).append("</Value></AverageHeartRateBpm>") }
        s.maxHr?.let { sb.append("<MaximumHeartRateBpm><Value>").append(it).append("</Value></MaximumHeartRateBpm>") }
        sb.append("<Intensity>Active</Intensity><TriggerMethod>Manual</TriggerMethod><Track>")
        for (p in s.points) {
            sb.append("<Trackpoint><Time>").append(p.time.truncatedTo(ChronoUnit.SECONDS)).append("</Time>")
            sb.append("<DistanceMeters>").append("%.1f".format(java.util.Locale.US, p.distanceM)).append("</DistanceMeters>")
            p.hr?.let { sb.append("<HeartRateBpm><Value>").append(it).append("</Value></HeartRateBpm>") }
            sb.append("</Trackpoint>")
        }
        sb.append("</Track></Lap></Activity></Activities></TrainingCenterDatabase>\n")
        return sb.toString()
    }
}
