import kotlin.test.assertEquals

// Single-property value class without @JvmInline
@Redacted
value class SingleField(val ssn: String)

fun box(): String {
  assertEquals("SingleField(██)", SingleField("123-456-7890").toString())
  return "OK"
}
