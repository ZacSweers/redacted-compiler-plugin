import kotlin.test.assertEquals
import kotlin.jvm.JvmInline

@Redacted
@JvmInline
value class ValueClass(val ssn: String)

@Redacted
interface Sensitive

@JvmInline
value class InheritsRedacted(val ssn: String) : Sensitive

fun box(): String {
  val valueClass = ValueClass("123-456-7890")
  assertEquals("ValueClass(██)", valueClass.toString())
  assertEquals("InheritsRedacted(ssn=██)", InheritsRedacted("123-456-7890").toString())
  return "OK"
}
