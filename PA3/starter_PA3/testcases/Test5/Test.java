class A {
    A f;
    int g;
}

class Test {
    public static void main(String[] args) {
        A a = new A();
        a.f = new A();
        a.f.g = 10; 
    }
}