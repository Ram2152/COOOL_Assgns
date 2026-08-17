public class Test {
    static B global;

    static class A {
        int x;
    }

    static class B {
        A a;
        void foo(B b) {
            A p = new A();
            b.a = p;
            global = b;
        }
    }

    public static void main(String[] args) {
        A a = new A();
        B b = new B();
        b.a = a;
        b.foo(b);
    }
}