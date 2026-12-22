package mirrors;

/**
 * Mirror of the rewisp/jc bug 2026-12-22 (N131): a trailing line comment on a member's line must stay
 * on that line when a member is inserted after it; an own-line comment before the closing brace is
 * kept as a closing comment.
 */
public class TrailingCommentOnMember {
    private int value = 1;
    private String label = "a";   // trailing comment
    // own-line comment before close
}
