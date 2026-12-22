package mirrors;

/**
 * Mirror of the supply finding (TerrainCalcStepBarsTemplate.java): a comment inside enum-constant
 * args (a block comment inside the constant's parens) stays in the raw args only and must not
 * re-attach as leading comment of the first constant-body member.
 */
public enum SupplyEnumConstantWithCommentArgs {
    X(/* wide */) {
        @Override public String toString() { return "x"; }
    },
    Z(/* deep */) {
        public boolean isX() { return false; }
    };
}
