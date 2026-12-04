// RENDER_DIAGNOSTICS_FULL_TEXT

value class CustomToStringMultiField(val a: Int, @Redacted val b: Int) {
  override fun <!REDACTED_ERROR!>toString<!>(): String = "foo"
}
