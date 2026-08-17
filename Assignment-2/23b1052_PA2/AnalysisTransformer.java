import java.util.*;

import soot.*;
import soot.toolkits.graph.BriefUnitGraph;  
import soot.toolkits.graph.UnitGraph;
import soot.toolkits.scalar.ForwardFlowAnalysis;
// AssignStmt, Local, SootField, Unit, Body, BodyTransformer, NewExpr, Value
import soot.jimple.InstanceFieldRef;
import soot.jimple.InstanceInvokeExpr;
import soot.jimple.InvokeStmt;
import soot.jimple.AssignStmt;
import soot.jimple.IdentityStmt;
import soot.jimple.NewExpr;
import soot.jimple.internal.JIdentityStmt;

class PTGraph {
    // Maintains the points-to information for both stack and heap variables at a given program point
    Map<Local, Set<Integer>> stackMap = new HashMap<>(); // Mapping from stack variables to sets of object IDs
    Map<Integer, Map<SootField, Set<Integer>>> heapMap = new HashMap<>(); // Mapping from object IDs to their fields and the sets of object IDs they point to

    public void addStackPointer(Local local, int objectId) {
        stackMap.computeIfAbsent(local, k -> new HashSet<>()).add(objectId);
    }

    public void addHeapPointer(int objectId, SootField field, int pointedObjectId) {
        heapMap.computeIfAbsent(objectId, k -> new HashMap<>())
               .computeIfAbsent(field, k -> new HashSet<>())
               .add(pointedObjectId);
    }

    public void copyFrom(PTGraph other) {
        stackMap.clear();
        heapMap.clear();
        for (Map.Entry<Local, Set<Integer>> entry : other.stackMap.entrySet()) {
            stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).addAll(entry.getValue());
        }
        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : other.heapMap.entrySet()) {
            int objectId = entry.getKey();
            for (Map.Entry<SootField, Set<Integer>> fieldEntry : entry.getValue().entrySet()) {
                heapMap.computeIfAbsent(objectId, k -> new HashMap<>())
                       .computeIfAbsent(fieldEntry.getKey(), k -> new HashSet<>())
                       .addAll(fieldEntry.getValue());
            }
        }
    }

    public Set<Integer> getObjectsPointedBy(Local local) {
        Set<Integer> result = new HashSet<>();

        if (stackMap.containsKey(local)) {
            for (Integer obj : stackMap.get(local)) {
                if (obj != null) {
                    result.add(obj);
                }
            }
        }

        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        PTGraph other = (PTGraph) obj;
        if (!stackMap.equals(other.stackMap)) return false;
        if (!heapMap.equals(other.heapMap)) return false;
        return true;
    }

    @Override
    public int hashCode() {
        int result = stackMap.hashCode();
        result = 31 * result + heapMap.hashCode();
        return result;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();

        sb.append("Stack:\n");
        for (Map.Entry<Local, Set<Integer>> entry : stackMap.entrySet()) {
            sb.append("  ")
            .append(entry.getKey())
            .append(" -> ")
            .append(entry.getValue())
            .append("\n");
        }

        sb.append("Heap:\n");
        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : heapMap.entrySet()) {
            int objId = entry.getKey();
            sb.append("  Object ").append(objId).append(":\n");

            for (Map.Entry<SootField, Set<Integer>> fieldEntry : entry.getValue().entrySet()) {
                sb.append("    ")
                .append(fieldEntry.getKey().getName())
                .append(" -> ")
                .append(fieldEntry.getValue())
                .append("\n");
            }
        }

        return sb.toString();
    }

    public void clearHeapPointer(int objectId, SootField field) {
        if (heapMap.containsKey(objectId)) {
            Map<SootField, Set<Integer>> fieldMap = heapMap.get(objectId);
            if (fieldMap.containsKey(field)) {
                fieldMap.get(field).clear();
            }
        }
    }
}

class MyForwardAnalyzer extends ForwardFlowAnalysis<Unit, PTGraph> {
    private int idnum = 1;
    private Map<Unit, Integer> unitIds = new HashMap<>();
    
    public MyForwardAnalyzer(UnitGraph graph) {
        super(graph);
        doAnalysis();
    }
    
    @Override
    protected void flowThrough(PTGraph in, Unit unit, PTGraph out) {
        // Copy the input to the output by default
        copy(in, out);

        if (!unitIds.containsKey(unit)) {
            unitIds.put(unit, idnum++);
        }
        
        // Here we would implement the logic to update 'out' based on the type of 'unit'
        // For example, if 'unit' is an assignment statement, we would update the points-to information accordingly
        // This is where the core of the points-to analysis logic would be implemented
        
        // Identity Statements (this / parameters)
        if (unit instanceof JIdentityStmt) {
            IdentityStmt stmt = (IdentityStmt) unit;
            Value left = stmt.getLeftOp();
            
            if (left instanceof Local) {
                Local l = (Local) left;
                
                // Treat parameters/this as fresh abstract objects
                int objId = unitIds.get(unit);
                out.addStackPointer(l, objId);
            }
            return;
        }
        
        // Assignment Statements
        if (unit instanceof AssignStmt) {
            AssignStmt stmt = (AssignStmt) unit;
            
            Value left = stmt.getLeftOp();
            Value right = stmt.getRightOp();
            
            // Primitive assignments (e.g., x.f = 5) or other unsupported cases: we conservatively clear the points-to information for the left-hand side local variable
            if (left instanceof InstanceFieldRef && right.getType() instanceof PrimType && !(right instanceof InstanceFieldRef)) {
                InstanceFieldRef fieldRef = (InstanceFieldRef) left;

                Local base = (Local) fieldRef.getBase();
                SootField field = fieldRef.getField();

                Set<Integer> baseObjects = in.getObjectsPointedBy(base);
                int objectId = unitIds.get(unit);

                for (int objId : baseObjects) {
                    // Clear any previous points-to information for this field of the base objects
                    // Assign the next object ID to this field of the base objects to represent the new abstract object created by this assignment
                    out.clearHeapPointer(objId, field);
                    out.addHeapPointer(objId, field, objectId);
                }
                return;    
            }

            // Case 1: x = new T
            if (right instanceof NewExpr && left instanceof Local) {
                Local l = (Local) left;
                
                int objId = unitIds.get(unit);
                out.stackMap.remove(l); // Clear any previous points-to information for this local
                out.addStackPointer(l, objId);
                return;
            }

            // Case 2: x = y
            if (left instanceof Local && right instanceof Local) {
                Local l = (Local) left;
                Local r = (Local) right;

                Set<Integer> pts = in.getObjectsPointedBy(r);
                for (int objId : pts) {
                    out.stackMap.remove(l); // Clear any previous points-to information for this local
                    out.addStackPointer(l, objId);
                }
                return;
            }

            // Case 3: x = y.f
            if (left instanceof Local && right instanceof InstanceFieldRef) {
                Local l = (Local) left;
                InstanceFieldRef fieldRef = (InstanceFieldRef) right;

                Local base = (Local) fieldRef.getBase();
                SootField field = fieldRef.getField();

                Set<Integer> baseObjects = in.getObjectsPointedBy(base);
                out.stackMap.remove(l);

                for (int objId : baseObjects) {
                    if (in.heapMap.containsKey(objId)) {
                        Map<SootField, Set<Integer>> fieldMap = in.heapMap.get(objId);
                        if (fieldMap.containsKey(field)) {
                            for (int target : fieldMap.get(field)) {
                                out.addStackPointer(l, target);
                            }
                        }
                    }
                }
                return;
            }

            // Case 4: x.f = y
            if (left instanceof InstanceFieldRef && right instanceof Local) {
                InstanceFieldRef fieldRef = (InstanceFieldRef) left;

                Local base = (Local) fieldRef.getBase();
                SootField field = fieldRef.getField();
                Local r = (Local) right;

                Set<Integer> baseObjects = in.getObjectsPointedBy(base);
                Set<Integer> rhsObjects = in.getObjectsPointedBy(r);

                // Clear any previous points-to information for this field of the base objects
                for (int objId : baseObjects) {
                    out.clearHeapPointer(objId, field);
                }

                for (int objId : baseObjects) {
                    for (int target : rhsObjects) {
                        out.addHeapPointer(objId, field, target);
                    }
                }
                return;
            }

        }

        // Invoke Statement
        if (unit instanceof InvokeStmt) {
            InvokeStmt stmt = (InvokeStmt) unit;

            // Clear the heap map for all fields of every base object in the arguments of the method call, since we are treating method calls as black boxes that can modify any field of any base object in the arguments
            for (Value arg : stmt.getInvokeExpr().getArgs()) {
                if (arg instanceof Local) {
                    Local argLocal = (Local) arg;
                    Set<Integer> argObjects = out.getObjectsPointedBy(argLocal);
                    while(argObjects.size() != 0) {
                        // Create a new Set<Integer> Objects and add all from Heap[objId, field] to it and equate it to argObjects at the end of loop
                        Set<Integer> newArgObjects = new HashSet<>();
                        for (int objId : argObjects) {
                            if (out.heapMap.containsKey(objId)) {
                                Map<SootField, Set<Integer>> fieldMap = out.heapMap.get(objId);
                                for (SootField field : fieldMap.keySet()) {
                                    newArgObjects.addAll(fieldMap.get(field));
                                }
                            }
                        }
                        argObjects = newArgObjects;
                    }
                }
            }

            // Clear the heap map for all fields of the base object of the method call, since we are treating method calls as black boxes that can modify any field of the base object
            if (stmt.getInvokeExpr() instanceof InstanceInvokeExpr) {
                InstanceInvokeExpr invokeExpr = (InstanceInvokeExpr) stmt.getInvokeExpr();
                Value base = invokeExpr.getBase();
                if (base instanceof Local) {
                    Local baseLocal = (Local) base;
                    Set<Integer> baseObjects = out.getObjectsPointedBy(baseLocal);
                    while(baseObjects.size() != 0) {
                        // Create a new Set<Integer> Objects and add all from Heap[objId, field] to it and equate it to baseObjects at the end of loop
                        Set<Integer> newBaseObjects = new HashSet<>();
                        for (int objId : baseObjects) {
                            if (out.heapMap.containsKey(objId)) {
                                Map<SootField, Set<Integer>> fieldMap = out.heapMap.get(objId);
                                for (SootField field : fieldMap.keySet()) {
                                    newBaseObjects.addAll(fieldMap.get(field));
                                    out.clearHeapPointer(objId, field);
                                }
                            }
                        }
                        baseObjects = newBaseObjects;
                    }
                }
            }
        }
    }

    @Override
    protected PTGraph newInitialFlow() {
        return new PTGraph();
    }

    @Override
    protected void merge(PTGraph in1, PTGraph in2, PTGraph out) {
        // For loaded objects, we take only those that are present in both in1 and in2 (intersection)
        out.stackMap.clear();
        out.heapMap.clear();
        for (Map.Entry<Local, Set<Integer>> entry : in1.stackMap.entrySet()) {
            out.stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).addAll(entry.getValue());
        }
        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : in1.heapMap.entrySet()) {
            int objectId = entry.getKey();
            for (Map.Entry<SootField, Set<Integer>> fieldEntry : entry.getValue().entrySet()) {
                out.heapMap.computeIfAbsent(objectId, k -> new HashMap<>())
                           .computeIfAbsent(fieldEntry.getKey(), k -> new HashSet<>())
                           .addAll(fieldEntry.getValue());
            }
        }

        for (Map.Entry<Local, Set<Integer>> entry : in2.stackMap.entrySet()) {
            out.stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).addAll(entry.getValue());
        }
        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : in2.heapMap.entrySet()) {
            int objectId = entry.getKey();
            for (Map.Entry<SootField, Set<Integer>> fieldEntry : entry.getValue().entrySet()) {
                out.heapMap.computeIfAbsent(objectId, k -> new HashMap<>())
                           .computeIfAbsent(fieldEntry.getKey(), k -> new HashSet<>())
                           .addAll(fieldEntry.getValue());
            }
        }

        for (Map.Entry<Local, Set<Integer>> entry : out.stackMap.entrySet()) {
            if (entry.getValue().size() == 1 ){
                if (in1.stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).size() != 1 || in2.stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).size()!=1) {
                    entry.getValue().add(null);
                }
            }
        }
    }

    @Override
    protected void copy(PTGraph source, PTGraph dest) {
        dest.stackMap.clear();
        dest.heapMap.clear();
        for (Map.Entry<Local, Set<Integer>> entry : source.stackMap.entrySet()) {
            dest.stackMap.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).addAll(entry.getValue());
        }
        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : source.heapMap.entrySet()) {
            int objectId = entry.getKey();
            for (Map.Entry<SootField, Set<Integer>> fieldEntry : entry.getValue().entrySet()) {
                dest.heapMap.computeIfAbsent(objectId, k -> new HashMap<>())
                           .computeIfAbsent(fieldEntry.getKey(), k -> new HashSet<>())
                           .addAll(fieldEntry.getValue());
            }
        }
    }
}

public class AnalysisTransformer extends BodyTransformer {
    private Map<String, List<String>> redundancyMap = new TreeMap<>();

    @Override
    protected void internalTransform(Body body, String phaseName, Map<String, String> options) {
        if (body.getMethod().isConstructor()) {
            return; // Skip constructors for simplicity
        }

        SootMethod method = body.getMethod();
        String className = method.getDeclaringClass().getName();
        String methodName = method.getName();
        String key = className + ":" + methodName;

        UnitGraph graph = new BriefUnitGraph(body);
        MyForwardAnalyzer analyzer = new MyForwardAnalyzer(graph); 

        // After the analysis is done, we can iterate over the units and print the points-to information
        for (Unit unit : graph) {
            PTGraph in = analyzer.getFlowBefore(unit);
            int lineno = unit.getJavaSourceStartLineNumber();

            // Print the points-to information for debugging
            // System.out.println("Unit: " + unit);
            // System.out.println("In:\n" + in);
            // System.out.println("Out:\n" + out);
            if (unit instanceof AssignStmt) {
                // For every load * = x.f, make target set of the load to be the same as the all objects pointed by x.f
                // Then iterate through the stack map and check if any local variable (non-temporary) has the same target set as the load. If yes, then mark that local variable as redundant. 
                AssignStmt stmt = (AssignStmt) unit;
                Value left = stmt.getLeftOp();
                Value right = stmt.getRightOp();
                
                if (left instanceof Local && right instanceof InstanceFieldRef) {
                    Local l = (Local) left;
                    InstanceFieldRef fieldRef = (InstanceFieldRef) right;

                    Local base = (Local) fieldRef.getBase();
                    SootField field = fieldRef.getField();

                    if (field.isStatic()) {
                        continue;
                    }

                    Set<Integer> baseObjects = in.getObjectsPointedBy(base);
                    Set<Integer> loadPts = new HashSet<>();

                    for (int objId : baseObjects) {
                        if (in.heapMap.containsKey(objId)) {
                            Map<SootField, Set<Integer>> fieldMap = in.heapMap.get(objId);
                            if (fieldMap.containsKey(field)) {
                                loadPts.addAll(fieldMap.get(field));
                            }
                        }
                    }

                    if (loadPts.size() != 1) {
                        continue; // No points-to information for this load, skip redundancy check
                    }

                    // Check for redundancy
                    for (Map.Entry<Local, Set<Integer>> entry : in.stackMap.entrySet()) {
                        Local localVar = entry.getKey();
                        Set<Integer> localPts = entry.getValue();

                        if (!localVar.getName().startsWith("$") && localPts.equals(loadPts)) {
                            // System.out.println(lineno + ":" + right + " " + localVar);
                            List<String> redundancies = redundancyMap.computeIfAbsent(key, k -> new ArrayList<>());
                            redundancies.add(lineno + ":" + right + " " + localVar);
                            break; // No need to check other local variables once we find a match
                        }
                    }
                }
            }
        }
    }

    public void printResults() {

        for (String method : redundancyMap.keySet()) {

            System.out.println(method);

            List<String> redundancies = redundancyMap.get(method);

            for (String r : redundancies) {
                System.out.println(r);
            }
        }
    }
}

