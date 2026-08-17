import java.util.Map;
import soot.SceneTransformer;
import soot.*;
import soot.Type;
import java.util.*;

    public class SampleSceneTransform extends SceneTransformer {


    /**
     * This method is invoked by Soot once the entire program has been loaded.
     * Implement your analysis logic here to iterate over all application classes
     * and print the required information in the specified format.
     */
    @Override
    protected void internalTransform(String phaseName, Map<String, String> options) {
        List<SootClass> classes = new ArrayList<>();
        for (SootClass sc : Scene.v().getApplicationClasses()) {
            if ( sc.isAbstract() ) continue;
            if ( sc.isInterface() ) continue;
            classes.add(sc);
        }
        classes.sort(Comparator.comparing(SootClass::getName));

        for (SootClass sc : classes){
            printClassInfo(sc);
        }
    }

    private void printClassInfo(SootClass sc) {
        System.out.println("CLASS " + sc.getName());

        printFieldsIncludingAncestors(sc);

        System.out.println("OBJECT_SIZE " + getObjectSize(sc));

        printMethodsIncludingAncestors2(sc);

        System.out.println("END_CLASS");
        System.out.println("\n");
    }

    private String getObjectSize(SootClass sc){
        int sz = 12;

        List<SootClass> hierarchy = getClassHierarchy(sc);

        for (SootClass cls : hierarchy){
            for (SootField fld : cls.getFields()){
                if ( fld.isStatic() ) continue;

                long fieldsize = getTypeSize(fld.getType());
                sz += fieldsize;
            }
        }

        return String.valueOf(sz);
    }

    private long getTypeSize(Type t){
        if ( t instanceof ByteType || t instanceof BooleanType ) return 1;
        if ( t instanceof ShortType || t instanceof CharType ) return 2;
        if ( t instanceof IntType || t instanceof FloatType ) return 4;
        if ( t instanceof LongType || t instanceof DoubleType ) return 8; 
        if ( t instanceof RefType || t instanceof ArrayType ) return 4;

        throw new RuntimeException("Unknown type : " + t);
    }

    private void printFieldsIncludingAncestors(SootClass sc){
        System.out.println("FIELDS");

        List<SootClass> hierarchy = getClassHierarchy(sc);

        for (SootClass cls : hierarchy){
            for (SootField fld : cls.getFields()){
                if ( fld.isStatic() ) continue;
                System.out.println(fld.getDeclaringClass()+"::"+fld.getType()+" "+fld.getName());
            }
        }
    }

    private List<SootClass> getClassHierarchy(SootClass sc){
        List<SootClass> hierarchy = new ArrayList<>();
        SootClass current = sc;

        while(true){
            hierarchy.add(current);

            if ( !current.hasSuperclass() ) break;
            current = current.getSuperclass();

            if ( !current.isApplicationClass() ) break;
        }

        Collections.reverse(hierarchy);
        return hierarchy;
    }

    private void printMethodsIncludingAncestors(SootClass sc){
        System.out.println("METHODS");

        Map<SootClass, List<SootMethod>> methods = new LinkedHashMap<>();
        Set<String> signatures = new HashSet<>();

        SootClass current = sc;
        while (true){
            for (SootMethod method : current.getMethods()) {
                if ( method.isConstructor() ) continue;
                if ( method.isStatic() ) continue;

                String sig = method.getSubSignature();
                if ( signatures.contains(sig) ) continue;   
                signatures.add(sig);
                methods.computeIfAbsent(current, k -> new ArrayList<>()).add(method);
            }

            if ( !current.hasSuperclass() ) break;
            current = current.getSuperclass();

            if ( !current.isApplicationClass() ) break;
        }

        List<SootClass> hierarchy = getClassHierarchy(sc);
        for (SootClass cls : hierarchy){
            List<SootMethod> classmethods = methods.get(cls);
            if ( classmethods == null ) continue;
        
            for ( SootMethod m : classmethods ){
                System.out.println(formalMethod(m));
            }
        }
    }

    private void printMethodsIncludingAncestors2(SootClass sc){
        System.out.println("METHODS");

        Map<String, SootMethod> sigToMethod = new LinkedHashMap<>();
        Set<String> signatures = new HashSet<>();

        SootClass current = sc;
        while (true){
            for (SootMethod method : current.getMethods()) {
                if ( method.isConstructor() ) continue;
                if ( method.isStatic() ) continue;

                String sig = method.getSubSignature();
                if ( signatures.contains(sig) ) continue;   
                signatures.add(sig);
                sigToMethod.put(sig, method);
            }

            if ( !current.hasSuperclass() ) break;
            current = current.getSuperclass();

            if ( !current.isApplicationClass() ) break;
        }

        List<SootClass> hierarchy = getClassHierarchy(sc);
        for (SootClass cls : hierarchy){
            for ( SootMethod method : cls.getMethods() ) {
                String sig = method.getSubSignature();

                if (!signatures.remove(sig)) {
                    continue;
                }

                SootMethod toPrint = sigToMethod.get(sig);
                System.out.println(formalMethod(toPrint));
            }
        }
    }

    private String formalMethod(SootMethod m){
        StringBuilder sb = new StringBuilder();

        sb.append(m.getDeclaringClass().getName());
        sb.append("::");

        sb.append(m.getReturnType());
        sb.append(" ");

        sb.append(m.getName());
        sb.append("(");

        List<Type> params = m.getParameterTypes();
        for(int i = 0; i < params.size(); i++){
            sb.append(params.get(i));
            if (i < params.size() - 1) {
                sb.append(", ");
            }
        }

        sb.append(")");

        return sb.toString();
    }

    
}