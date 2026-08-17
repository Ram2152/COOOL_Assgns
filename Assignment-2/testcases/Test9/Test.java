class Node {
    Node f1;
    Node f2;
    Node g;

    Node() {
    }

    public void foo(Node x, Node y, int i) {
        x.f2 = y;
    }
}

public class Test {
    public static void main(String[] args) {

        Node a = new Node(); // O17
        a.f1 = new Node(); // O18
        Node b = new Node(); // O19
        b.f1 = new Node(); // O20
        a.f2 = new Node(); // O21
        a.foo(a, b, 1);
    }
}