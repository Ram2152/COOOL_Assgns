public class Test {
    static B global;

    static class A {
        int x;
    }

    static class B {
        A a;
        void foo(B b) {
            A p = new A(); // O11
            b.a = p;       // O19.a is overwritten to point to O11
            global = b;    // O19 escapes to static field
        }
    }

    public static void main(String[] args) {
        A a = new A(); // O18
        B b = new B(); // O19
        b.a = a;
        b.foo(b);      // Line of interest

        // O18 is NOT scalar replaceable
        // O19 is NOT scalar replaceable (escapes)
        // O11 is NOT scalar replaceable (escapes via O19)
    }
}