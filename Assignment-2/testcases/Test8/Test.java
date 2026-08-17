class A{
    A x;
}

class B{
    A y;
    void foo(A a){
        a.x.x = new A(); // O8
        y = new A(); // O9
    }
}

public class Test{
    public static void main(String[] args) {
        B b = new B(); // O15
        A a = new A(); // O16
        a.x = new A(); // O17
        b.foo(a);
    }
}

// I would expect:
// O8 = N (escapes since assigned to field of parameter)
// O9 = N (escapes since assigned to field of object)
// O15 = N (a field of the `this` pointer is written to in foo)
// O16 = Y[18]
// O17 = N (a field of it is written to in foo)