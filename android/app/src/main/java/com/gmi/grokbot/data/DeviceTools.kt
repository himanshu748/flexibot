package com.gmi.grokbot.data

import java.math.BigDecimal
import java.math.MathContext
import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.*

/** Pure, read-only operations. No file access, command execution or third-party requests. */
internal object DeviceTools {
    private val operations = listOf("add", "subtract", "multiply", "divide", "percent_of")
    private val units = mapOf(
        "m" to ("length" to "1"), "km" to ("length" to "1000"),
        "mi" to ("length" to "1609.344"), "ft" to ("length" to "0.3048"),
        "cm" to ("length" to "0.01"), "in" to ("length" to "0.0254"),
        "kg" to ("mass" to "1"), "g" to ("mass" to "0.001"), "lb" to ("mass" to "0.45359237"),
        "min" to ("time" to "60"), "h" to ("time" to "3600"), "s" to ("time" to "1"),
    )

    private fun field(type: String, options: Collection<String>? = null) = buildJsonObject {
        put("type", type)
        if (options != null) put("enum", JsonArray(options.map { JsonPrimitive(it) }))
    }

    private fun tool(name: String, description: String, vararg fields: Pair<String, JsonObject>) =
        buildJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", name)
                put("description", description)
                putJsonObject("parameters") {
                    put("type", "object")
                    put("properties", JsonObject(fields.toMap()))
                    put("required", JsonArray(fields.map { JsonPrimitive(it.first) }))
                    put("additionalProperties", false)
                }
            }
        }

    val schemas = JsonArray(listOf(
        tool("calculate", "Compute a op b. percent_of means a percent of b.",
            "op" to field("string", operations), "a" to field("number"), "b" to field("number")),
        tool("convert_units", "Convert length, mass or time between compatible units.",
            "value" to field("number"), "from" to field("string", units.keys), "to" to field("string", units.keys)),
        tool("world_clock", "Get the current date and time in one IANA zone such as Asia/Kolkata.",
            "zone" to field("string"))
    ))

    private val precision = MathContext.DECIMAL128
    private fun BigDecimal.render() = stripTrailingZeros().toPlainString()

    fun execute(name: String, args: JsonObject, clock: Clock = Clock.systemUTC()): String {
        fun read(key: String) = args.getValue(key).jsonPrimitive.content
        fun number(key: String): BigDecimal {
            val raw = read(key)
            require(raw.length <= 48)
            return raw.toBigDecimal().also { require(it.scale() in -48..48) }
        }
        return when (name) {
            "calculate" -> {
                val a = number("a")
                val b = number("b")
                when (read("op")) {
                    "add" -> a + b
                    "subtract" -> a - b
                    "multiply" -> a * b
                    "divide" -> a.divide(b, precision)
                    "percent_of" -> (a * b).movePointLeft(2)
                    else -> error("Unknown operation")
                }.render()
            }
            "convert_units" -> {
                val from = units.getValue(read("from"))
                val to = units.getValue(read("to"))
                require(from.first == to.first)
                val result = (number("value") * from.second.toBigDecimal()).divide(to.second.toBigDecimal(), precision)
                "${result.render()} ${read("to")}"
            }
            "world_clock" -> ZonedDateTime.now(clock.withZone(ZoneId.of(read("zone"))))
                .format(DateTimeFormatter.ISO_ZONED_DATE_TIME)
            else -> error("Unknown device tool")
        }
    }
}
