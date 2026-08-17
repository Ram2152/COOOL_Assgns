class A {
    int f;
}

class Test {
    public static void main(String[] args) {
        A a = new A(); // O7
        A c = new A(); // O8
        A b;
        if (args.length > 0) {
            b = a;
            b.f = 10;
        } else {
            b = c;
            b.f = 10;
        }
        // so O7 and O8 replacable if this (above) is the last line

        int x = b.f; // adding this line makes both non-replacable
    }
}