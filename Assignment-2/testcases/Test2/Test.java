class A {
    int f;
}

class Test {
    public static void main(String[] args) {
        A a = new A(); // O0
        A c = new A(); // O1
        A b;
        if (args.length > 0) {
            b = a;
        } else {
            b = c;
        }
        
        b.f = 10;
    }
}