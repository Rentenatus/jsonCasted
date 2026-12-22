package mirrors;

/**
 * Mirror of the supply finding: a block comment inside anonymous-class args (new Runnable with a
 * comment in its parens) stays in headerParamsRaw only and must not re-attach as leading comment of
 * the first anon member.
 */
public class SupplyAnonClassWithCommentArgs {
    Runnable r = new Runnable(/* why */) {
        public void run() { }
    };
}
