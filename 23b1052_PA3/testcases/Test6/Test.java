class A {
    A f;
    int g;
}

class Test {
    public static void main(String[] args) {
        A a = new A();
        A b = new A();
        a.f = b;
        b.g = 10;
    }
}