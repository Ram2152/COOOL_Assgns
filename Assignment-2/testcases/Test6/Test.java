class A {
    A f;
    int g;
}

class Test {
    public static void main(String[] args) {
        A a = new A(); // O8
        A b = new A(); // O9
        a.f = b;
        b.g = 10;
    }
}