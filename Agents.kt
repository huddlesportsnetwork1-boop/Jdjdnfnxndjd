package com.openjarvis.android

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.*

interface Tool { val name: String; val description: String; suspend fun run(input: String): String }

class TimeTool : Tool {
    override val name = "time"; override val description = "Current date and time. Input ignored."
    override suspend fun run(input: String) = Date().toString()
}

class CalendarTool(private val ctx: Context) : Tool {
    override val name = "calendar"; override val description = "Events in the next 24 hours. Input ignored."
    override suspend fun run(input: String): String = try {
        val now = System.currentTimeMillis()
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(b, now); ContentUris.appendId(b, now + 86_400_000L)
        val fmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        val out = StringBuilder()
        ctx.contentResolver.query(b.build(),
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
            null, null, "begin ASC")?.use { c ->
            while (c.moveToNext()) out.append("- ${fmt.format(Date(c.getLong(1)))}: ${c.getString(0)}\n")
        }
        out.toString().ifBlank { "No events." }
    } catch (e: SecurityException) { "Calendar permission not granted." }
}

/** Thought -> Action -> Observation loop, like OpenJarvis' native_react agent. */
class ReActAgent(private val engine: Engine, private val tools: List<Tool>, private val maxSteps: Int = 5) {
    suspend fun run(question: String): String {
        val toolDoc = tools.joinToString("\n") { "${it.name}: ${it.description}" }
        var scratch = "Answer the question. Tools:\n$toolDoc\n\nFormat:\nThought: ...\nAction: <tool name>\n" +
            "Action Input: <input>\n(stop and wait for Observation)\nWhen done:\nFinal Answer: <answer>\n\nQuestion: $question\n"
        repeat(maxSteps) {
            val out = engine.generate(scratch).substringBefore("Observation:")
            if ("Final Answer:" in out) return out.substringAfter("Final Answer:").trim()
            val m = Regex("Action:\\s*(.+)\\s*\\nAction Input:\\s*(.*)").find(out) ?: return out.trim()
            val tool = tools.find { it.name.equals(m.groupValues[1].trim(), true) }
            val obs = tool?.run(m.groupValues[2].trim()) ?: "Unknown tool."
            scratch += "$out\nObservation: $obs\n"
        }
        return "I couldn't finish in $maxSteps steps."
    }
}
