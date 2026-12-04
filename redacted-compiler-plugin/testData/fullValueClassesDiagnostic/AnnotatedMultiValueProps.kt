// Property annotations are allowed on value classes with multiple properties.

value class AnnotatedMultiValueProps(val a: Int, @Redacted val b: Int)

@Redacted
value class RedactedWithUnredactedProp(@Unredacted val a: Int, val b: Int)
