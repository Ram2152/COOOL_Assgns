class A {
    A x;
}

class B {
    A y;
    void foo(A a) {
        a.x.x = new A();
        y = new A();
    }
}

public class Test {
    public static void main(String[] args) {
        B b = new B();
        A a = new A();
        a.x = new A();
        b.foo(a);
    }
}