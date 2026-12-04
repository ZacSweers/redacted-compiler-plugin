import kotlin.test.assertEquals

@Redacted
value class ClassRedacted(val name: String, val ssn: String)

value class PropertyRedacted(val name: String, @Redacted val ssn: String)

@Redacted
value class ClassRedactedWithUnredacted(@Unredacted val name: String, val ssn: String)

value class PrimitiveAndNullable(@Redacted val id: Int, val count: Long, @Redacted val note: String?)

value class WithArray(val tags: Array<String>, @Redacted val ssn: String)

fun box(): String {
  assertEquals("ClassRedacted(██)", ClassRedacted("Bob", "123-456-7890").toString())
  assertEquals(
    "PropertyRedacted(name=Bob, ssn=██)",
    PropertyRedacted("Bob", "123-456-7890").toString(),
  )
  assertEquals(
    "ClassRedactedWithUnredacted(name=Bob, ssn=██)",
    ClassRedactedWithUnredacted("Bob", "123-456-7890").toString(),
  )
  assertEquals(
    "PrimitiveAndNullable(id=██, count=2, note=██)",
    PrimitiveAndNullable(1, 2L, null).toString(),
  )
  assertEquals(
    "WithArray(tags=[a, b], ssn=██)",
    WithArray(arrayOf("a", "b"), "123-456-7890").toString(),
  )

  // Boxed through Any
  val boxed: Any = PropertyRedacted("Bob", "123-456-7890")
  assertEquals("PropertyRedacted(name=Bob, ssn=██)", boxed.toString())
  assertEquals("Value is PropertyRedacted(name=Bob, ssn=██)", "Value is $boxed")
  return "OK"
}
