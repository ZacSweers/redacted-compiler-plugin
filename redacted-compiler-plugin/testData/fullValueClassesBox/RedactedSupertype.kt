import kotlin.test.assertEquals

@Redacted
sealed interface Sensitive

value class SensitiveImpl(val name: String, val ssn: String) : Sensitive

value class SensitiveWithUnredacted(@Unredacted val name: String, val ssn: String) : Sensitive

@Redacted
sealed value class SealedRedacted

value class SealedChild(val name: String, val ssn: String) : SealedRedacted()

value class SealedChildWithUnredacted(@Unredacted val name: String, val ssn: String) :
  SealedRedacted()

fun box(): String {
  assertEquals(
    "SensitiveImpl(name=██, ssn=██)",
    SensitiveImpl("Bob", "123-456-7890").toString(),
  )
  assertEquals(
    "SensitiveWithUnredacted(name=Bob, ssn=██)",
    SensitiveWithUnredacted("Bob", "123-456-7890").toString(),
  )
  assertEquals("SealedChild(name=██, ssn=██)", SealedChild("Bob", "123-456-7890").toString())
  assertEquals(
    "SealedChildWithUnredacted(name=Bob, ssn=██)",
    SealedChildWithUnredacted("Bob", "123-456-7890").toString(),
  )

  val sealed: SealedRedacted = SealedChild("Bob", "123-456-7890")
  assertEquals("SealedChild(name=██, ssn=██)", sealed.toString())
  return "OK"
}
