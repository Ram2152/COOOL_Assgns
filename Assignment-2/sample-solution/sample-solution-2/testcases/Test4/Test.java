import java.util.Scanner;

class Node {
	Node f1;
	Node f2;
	Node g;
	static Node f3 = new Node();
	Node() {}
}


public class Test {

	public static void mysuper_srs_function(Node a)
	{
		return;
	}

	public static boolean getUserInput() {
		Scanner scanner = new Scanner(System.in);
		String name = scanner.nextLine();
		scanner.close();
		return name == "yes";
	}

	public static void main(String[] args) {
		// // Node a = new Node(); // O10
		// // Node b = new Node();
		// // a.f1 = new Node(); // O11
		// // a.f2 = new Node();
		// // a.f2 = a.f1;
		// // b.f1 = new Node();
		// // a.f3 = new Node();
		// Node a = new Node();
		// a.f3 = new Node();
		// Node d = a.f3;
		// a.f1 = a.f3;

		// // Node c;
		// // if (getUserInput())
		// // {
		// // 	c = a.f1;
		// // }
		// // else
		// // {
		// // 	c = b.f1;
		// // }
		// // a.f2 = a.f1;
		// // System.out.println(c);

		// Trying out multiple redundancies
		// Node a = new Node();
		// Node b = new Node();
		// a.f1 = new Node();
		// Node c = a.f1;
		// Node d = a.f1;
		// if (getUserInput())
		// {
		// 	c = a.f2;
		// 	System.out.println(c);
		// }
		// System.out.println(c);
		// c = a.f1;
		// b.f1 = a.f1;
		// System.out.println(c)
		Node a = new Node(); // 0
		Node b = new Node(); // 1
		b.f1 = new Node(); // 2
		a.f1 = new Node(); // 3
		a.f2 = new Node(); // 4
		a.f1.f1 = new Node(); // 5
		a.f1.f2 = new Node(); // 6
		b.f1.f1 = new Node(); // 7
		System.out.println("Dummy");
		Node t = b.f1;
		Node c = a.f1;
		while (getUserInput())
		{
			t = c;
			c = a.f2;
			b.f1.f2 = new Node(); // 8
		}
		// System.out.println(c);
		// System.out.println(t);
		System.out.println("Dummy");
		// b.f1 = b.f2;
		// System.out.println(t);
		// System.out.println(c);
		mysuper_srs_function(t);


		// System.out.println(t);
	}
}
