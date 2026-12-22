package mirrors;

/**
 * Mirror of the oagg finding (agg/attribute/handler/AvailableHandlers.java): comments inside an array
 * initializer stay in the raw initializer only and must not re-attach as leading comments of the next
 * member — otherwise print -> reparse -> print is not idempotent.
 */
public class OaggCommentInsideArrayInitializer {
    /**
     * This is the list to extend by new Handlers.
     */
    protected static String nameList[] = {"a", // first comment
// second comment
};

    /** javadoc of m */
    void m() { }
}
