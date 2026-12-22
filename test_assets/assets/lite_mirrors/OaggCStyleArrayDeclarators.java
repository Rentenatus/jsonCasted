package mirrors;

/**
 * Mirror of the oagg finding (agg/util/colim/IntArray.java, agg/attribute/parser/javaExpr/OpMemberNode.java):
 * C-style array declarators — 'int array[]' in fields and params — must normalize to 'int[]'.
 */
public class OaggCStyleArrayDeclarators {
    int array[];
    static protected String msgTexts[] = new String[20];

    public OaggCStyleArrayDeclarators(int array[]) {
        this.array = array;
    }

    protected static Object getMethod(Class<?> clazz, String name, Class<?> paramTypes[]) {
        return null;
    }
}
