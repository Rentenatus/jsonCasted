package mirrors;

/**
 * Mirror of a parser gap found during the 2026-12-22 refactor review: '@interface' source
 * declarations must parse as ANNOTATION_TYPE (not as an annotation usage), and annotation-method
 * default values ('default f(1));' with a stray closer) must not swallow following members.
 */
public @interface AnnotationTypeWithDefault {
    int x() default f(1));

    int y();
}
