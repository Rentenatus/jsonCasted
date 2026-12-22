package mirrors;

/**
 * Mirror of the whitebox-review findings (A1/A2): a stray ')' after a broken param list must not make
 * skipToSync swallow the following members; a stray ')' inside an initializer stays in the raw
 * initializer; one broken member inside an anon class becomes an ErrorNode on the anon type and the
 * rest of the anon class stays structured. This file is EXPECTED to carry exactly 2 recovery errors.
 */
public class ReviewStrayClosers {
    void brokenParams(int x, ) ;
    int brokenInit = f(1));
    int good = 2;
    void n() { }

    Runnable r = new Runnable() {
        public void run() { }
        void broken( { }
        int good2 = 3;
    };
}
