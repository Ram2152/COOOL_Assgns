class A {
    A f;
    int g;
}

class Test {
    public static void main(String[] args) {
        A a = new A(); // O8
        a.f = new A(); // O9
        a.f.g = 10;
    }
}