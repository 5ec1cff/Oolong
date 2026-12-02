package oolong.core.network.protobuf

/** Use when a response's error field is not at tag 1. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class ProtobufErrorField(val tag: Int)
