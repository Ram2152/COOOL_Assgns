import java.util.Scanner;

class Node {
	Node f1;
	Node f2;
	Node g;
	int f3;
	Node() {}
}


public class Test {

	public static void main(String[] args) {
			Node a = new Node();
			Node b = new Node();
			a.f3 = 10;
			b.f3 = 10;
			int t = b.f3;
			int c = a.f3;
			System.out.println(t);
			System.out.println(c);
			return;
	}
}
