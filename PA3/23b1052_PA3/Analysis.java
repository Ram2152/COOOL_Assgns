import java.util.*;
import java.util.concurrent.LinkedBlockingDeque;

import javax.print.attribute.HashAttributeSet;

import com.google.protobuf.MapEntry;

import fj.function.Integers;
import soot.*;
import soot.JastAddJ.IntegralType;
import soot.baf.Inst;
import soot.dava.internal.AST.ASTTryNode.container;
import soot.jimple.*;
import soot.jimple.internal.*;
import soot.jimple.toolkits.callgraph.CallGraph;
import soot.jimple.toolkits.callgraph.Edge;
import soot.toolkits.graph.*;
import soot.toolkits.scalar.*;

public class Analysis extends ForwardFlowAnalysis<Unit, Pgraph> {
    static Map<SootMethod, Map<Integer, Set<Integer>>> argLines = new HashMap<>();
    Map<Integer, Integer> lineNoToObjID = new LinkedHashMap<>(16, 0.75f, true);
    int objId = 0;
    Map<SootClass, Integer> StaticObjMap = new LinkedHashMap<>(16, 0.75f, true);
    Set<Integer> negSet = new HashSet<>();
    Map<Immediate, Integer> immediateToObjID = new LinkedHashMap<>(16, 0.75f, true);
    int thisobjID = -5;
    List<Integer> parameterobjIDs;
    Map<SootMethod, Boolean> resolvedMap;
    Map<SootMethod, List<Boolean>> scalarReplacableMap;
    Set<Integer> fieldsWritten = new HashSet<>();
    Set<Integer> escaped = new HashSet<>();
    Boolean resolved;
    CallGraph cg;
    SootMethod currentMethod;
    int num_args = 0;
    Map<Integer, Integer> ObjIDtolineNo;

    public Analysis(DirectedGraph<Unit> graph, Map<SootMethod, Boolean> rMap, Map<SootMethod, List<Boolean>> sMap, CallGraph c, SootMethod current) {
        super(graph);
        negSet.add(-1);
        parameterobjIDs = new ArrayList<>();
        resolvedMap = rMap;
        resolved = true;
        cg = c;
        scalarReplacableMap = sMap;
        ObjIDtolineNo = new HashMap<>();
        currentMethod = current;
        doAnalysis();
        for (Map.Entry<Integer, Integer> entry : lineNoToObjID.entrySet()) {
            ObjIDtolineNo.put(entry.getValue(), entry.getKey());
        }
        if (resolved) {
            // $ln("Resolved " + currentMethod);
            // System.out.println(argLines);
            resolvedMap.put(currentMethod, true);
            List<Boolean> newSValue = new ArrayList<>();
            if (currentMethod.isStatic()){
                newSValue.add(true);
            }
            else {
                if (fieldsWritten.contains(thisobjID) || escaped.contains(thisobjID)) {
                    newSValue.add(false);
                }
                else {
                    newSValue.add(true);
                }
            }

            for (int i = 0; i < parameterobjIDs.size(); i++) {
                Integer obj = parameterobjIDs.get(i);

                boolean isSafe = true;

                if (escaped.contains(obj) || fieldsWritten.contains(obj)) {
                    isSafe = false;
                }

                newSValue.add(isSafe);
            }
            // System.out.println("-------------------");
            // System.out.println(currentMethod);
            // System.out.println(newSValue);
            // System.out.println("--------------------");

            scalarReplacableMap.put(currentMethod, newSValue);  
        }
    }

    protected int getobjID() {
        int newID = objId;
        objId = objId + 1;
        return newID;
    }

    protected void handleIdentityStmt(JIdentityStmt stmt, Pgraph out) {
        Value lhs = stmt.getLeftOp();
        Value rhs = stmt.getRightOp();
        // Set<Integer> newSet = new HashSet<>();
        // newSet.add(-1);
        // out.sMap.put(lhs, newSet);
        if (rhs instanceof ParameterRef) {
            int ID;
            ID = getobjID();
            Set<Integer> newSet = new HashSet<>();
            newSet.add(ID);
            out.sMap.put(lhs, newSet);
            parameterobjIDs.add(ID);
            num_args = num_args + 1;
        }
        if (rhs instanceof ThisRef) {
            int ID;
            ID = getobjID();
            Set<Integer> newSet = new HashSet<>();
            newSet.add(ID);
            out.sMap.put(lhs, newSet);
            thisobjID = ID;
        }
    }

    protected void handleAssignStmt(Pgraph in, JAssignStmt stmt, Pgraph out) {
        Value lhs = stmt.getLeftOp();
        Value rhs = stmt.getRightOp();

        // New Expression
        if (rhs instanceof NewExpr && lhs instanceof Local) {
            int ID;
            int lineno = stmt.getJavaSourceStartLineNumber();
            int myID = lineno;
            if (lineNoToObjID.keySet().contains(myID)) {
                ID = lineNoToObjID.get(myID);
            }
            else {
                ID = getobjID();
            }
            Set<Integer> s = new HashSet<>();
            s.add(ID);
            out.sMap.put(lhs, s);
            out.hMap.put(ID, new LinkedHashMap<>(16, 0.75f, true));
            lineNoToObjID.put(myID, ID);
            return;
        }

        // Simple Assignment
        if (rhs instanceof Local && lhs instanceof Local) {
            Set<Integer> v = out.sMap.get(rhs);
            if (v == null || v.isEmpty()) {
                out.sMap.put(lhs, new HashSet<>());
            }
            else {
                out.sMap.put(lhs, new HashSet<>(v));
            }
            return;
        }

        // Field load: x = y.f
        if (rhs instanceof InstanceFieldRef && lhs instanceof Local) {
            InstanceFieldRef fr = (InstanceFieldRef) rhs;
            Value base = fr.getBase();
            SootField field = fr.getField();
            Set<Integer> bases = out.sMap.get(base);
            Set<Integer> results = new HashSet<>();

            if (bases.contains(-1)) {
                results.add(-1);
            }

            if (bases != null) {    
                for (int obj : bases) {
                    out.hMap.putIfAbsent(obj, new HashMap<>());
                    Map<SootField, Set<Integer>> fmap = out.hMap.get(obj);
                    if (fmap != null) {
                        Set<Integer> targets = fmap.get(field);
                        if (targets != null) {
                            results.addAll(targets);
                        }
                        else {
                            int ID = getobjID();
                            Set<Integer> objs = new HashSet<>();
                            objs.add(ID);
                            out.hMap.get(obj).put(field, objs);
                            results.add(ID);
                        }
                    }
                    else {
                        results.add(-1);
                    }
                }
            }
            out.sMap.put(lhs, results);
            // System.out.println(out.hMap);
            // System.out.println(out.sMap);
            return;
        }

        // Field store: a.f = b
        if (lhs instanceof InstanceFieldRef && rhs instanceof Local) {

            InstanceFieldRef fr = (InstanceFieldRef) lhs;
            Value base = fr.getBase();
            SootField field = fr.getField();

            Set<Integer> bases = out.sMap.getOrDefault(base, new HashSet<>());
            Set<Integer> rhsobjs = out.sMap.getOrDefault(rhs, new HashSet<>(negSet));

            Map<Integer, Set<Integer>> revMap = buildReverseMap(in.hMap);

            for (Integer obj : bases) {
                Set<Integer> reachable = getAllReverseReachable(obj, revMap);
                // System.out.println(reachable);
                fieldsWritten.addAll(reachable);
            }

            if (bases.size() == 1) {
                // System.out.println("Hiii");
                for (int obj : bases) {
                    if (obj == -1) {
                        continue;
                    }
                    out.hMap.putIfAbsent(obj, new HashMap<>());
                    Map<SootField, Set<Integer>> m = out.hMap.get(obj);
                    Set<Integer> newset = new HashSet<>(rhsobjs);
                    m.put(field, newset);
                }
            }
            else {
                for (int obj : bases) {
                    if (obj == -1) {
                        continue;
                    }
                    Set<Integer> oldset = out.hMap.getOrDefault(obj, new LinkedHashMap<>(16, 0.75f, true)).getOrDefault(field, new HashSet<>(negSet));
                    oldset.addAll(rhsobjs);
                    if (!out.hMap.keySet().contains(obj)) {
                        out.hMap.put(obj, new LinkedHashMap<>(16, 0.75f, true));
                    }
                    Map<SootField, Set<Integer>> obj_map = out.hMap.get(obj);
                    obj_map.put(field, oldset);
                }
            }
            return;
        }


        if (rhs instanceof StaticFieldRef && lhs instanceof Local) {
            if (!(lhs instanceof InstanceFieldRef)) {
                out.sMap.put(lhs, new HashSet<>(negSet));
            }
            return;
        }

        if (lhs instanceof StaticFieldRef) {
            Set<Integer> rhsobjs = new HashSet<>();
            collectReachable(rhs, in, rhsobjs);
            escaped.addAll(rhsobjs);
        }
        
        if (lhs instanceof Local && (rhs instanceof Immediate)) {
            int ID;
            Immediate rhsIM = (Immediate) rhs;

            if (immediateToObjID.keySet().contains(rhsIM)) {
                ID = immediateToObjID.get(rhsIM);
            }
            else {
                ID = getobjID();
            }
            Set<Integer> s = new HashSet<>();
            s.add(ID);
            out.sMap.put(lhs, s);
            out.hMap.put(ID, new LinkedHashMap<>(16, 0.75f, true));
            immediateToObjID.put(rhsIM, ID);
            return;
        }

        if (lhs instanceof InstanceFieldRef && rhs instanceof Immediate) {
            Immediate rhsIM = (Immediate) rhs;

            InstanceFieldRef fr = (InstanceFieldRef) lhs;
            Value base = fr.getBase();
            SootField field = fr.getField();

            Set<Integer> bases = out.sMap.getOrDefault(base, new HashSet<>());
            int ID;
            if (immediateToObjID.keySet().contains(rhsIM)) {
                ID = immediateToObjID.get(rhsIM);
            }
            else {
                ID = getobjID();
            }
            immediateToObjID.put(rhsIM, ID);
            Set<Integer> rhsobjs = new HashSet<>();
            rhsobjs.add(ID);

            Map<Integer, Set<Integer>> revMap = buildReverseMap(in.hMap);

            for (Integer obj : bases) {
                Set<Integer> reachable = getAllReverseReachable(obj, revMap);
                fieldsWritten.addAll(reachable);
            }

            if (bases.size() == 1) {
                for (int obj : bases) {
                    if (obj == -1) {
                        continue;
                    }
                    out.hMap.putIfAbsent(obj, new HashMap<>());
                    Map<SootField, Set<Integer>> m = out.hMap.get(obj);
                    Set<Integer> newset = new HashSet<>(rhsobjs);
                    m.put(field, newset);
                }
            }
            else {
                for (int obj : bases) {
                    if (obj == -1) {
                        continue;
                    }
                    Set<Integer> oldset = out.hMap.getOrDefault(obj, new LinkedHashMap<>(16, 0.75f, true)).getOrDefault(field, new HashSet<>(negSet));
                    oldset.addAll(rhsobjs);
                    if (!out.hMap.keySet().contains(obj)) {
                        out.hMap.put(obj, new LinkedHashMap<>(16, 0.75f, true));
                    }
                    Map<SootField, Set<Integer>> obj_map = out.hMap.get(obj);
                    obj_map.put(field, oldset);
                }
            }
            return;
        }
    }

    void collectReachable(Value base, Pgraph out, Set<Integer> killSet) {
        Set<Integer> newInts = out.sMap.get(base);

        if (newInts == null || newInts.isEmpty()) return;
        for (int i : newInts) {
            dfsHeap(i, out, killSet);
        }
    }

    Map<Integer, Set<Integer>> buildReverseMap(Map<Integer, Map<SootField, Set<Integer>>> hMap) {
        Map<Integer, Set<Integer>> revMap = new HashMap<>();

        for (Map.Entry<Integer, Map<SootField, Set<Integer>>> entry : hMap.entrySet()) {
            Integer src = entry.getKey();
            Map<SootField, Set<Integer>> fieldMap = entry.getValue();

            if (fieldMap == null) continue;

            for (Set<Integer> targets : fieldMap.values()) {
                if (targets == null) continue;

                for (Integer tgt : targets) {
                    if (tgt == null) continue;
                    revMap.computeIfAbsent(tgt, k-> new HashSet<>()).add(src);
                }
            }
        }

        return revMap;
    }

    Set<Integer> getAllReverseReachable(int target, Map<Integer, Set<Integer>> revMap) {
        Set<Integer> visited = new HashSet<>();
        Stack<Integer> stack = new Stack<>();

        stack.push(target);

        while(!stack.empty()) {
            int curr = stack.pop();
            if (visited.contains(curr)) continue;
            visited.add(curr);

            Set<Integer> parents = revMap.get(curr);
            if (parents != null) {
                for (Integer p : parents) {
                    if (p != null && !visited.contains(p)) {
                        stack.push(p);
                    }
                }
            }
        }

        return visited;
    }

    void dfsHeap(int node, Pgraph out, Set<Integer> killSet) {
        if (killSet.contains(node)) return;
        killSet.add(node);

        Map<SootField, Set<Integer>> children = out.hMap.get(node);
        if (children == null) {
            return;
        }
        for (Set<Integer> i : children.values()) {
            if (i == null) continue;
            for (Integer j : i) {
                dfsHeap(j, out, killSet);
            }
        }
    }

    protected void handleInvoke(Pgraph in, JInvokeStmt stmt, Pgraph out) {
        // Set<Integer> killSet = new HashSet<>();
        //     Value base = ((InstanceInvokeExpr) invoke).getBase();
        //     collectReachable(base, out, killSet);
        // }
        // if (invoke.getArgs() != null) {
        //     for (Value arg : invoke.getArgs()) {
        //         collectReachable(arg, out, killSet);
        //     }
        // }
        // for (int i : killSet) {
        //     out.hMap.put(i, new LinkedHashMap<>(16, 0.75f, true));
        // }
        InvokeExpr invoke = stmt.getInvokeExpr();
        if (invoke instanceof InstanceInvokeExpr) {
            if (stmt.containsInvokeExpr()) {
                Iterator<Edge> targets = cg.edgesOutOf(stmt);

                while (targets.hasNext()) {
                    Edge edge = targets.next();
                    SootMethod targetMethod = edge.tgt();
                    
                    if (!resolvedMap.getOrDefault(targetMethod, true)) {
                        Set<Integer> killSet = new HashSet<>();
                        if (invoke instanceof InstanceInvokeExpr) {
                            Value base = ((InstanceInvokeExpr) invoke).getBase();
                            collectReachable(base, out, killSet);
                        }
                        if (invoke.getArgs() != null) {
                            for (Value arg : invoke.getArgs()) {
                                collectReachable(arg, out, killSet);
                            }
                        }
                        for (int i : killSet) {
                            out.hMap.put(i, new LinkedHashMap<>(16, 0.75f, true));
                        }
                        resolved = false;
                        break;
                    }
                    else {
                        int lineno = stmt.getJavaSourceStartLineNumber();
                        if (!scalarReplacableMap.containsKey(targetMethod)) continue;
                        // System.out.println(currentMethod + " " + targetMethod);
                        List<Boolean> scalarList = scalarReplacableMap.get(targetMethod);
                        List<Value> args = invoke.getArgs();
                        // System.out.println(in.sMap);
                        if (invoke instanceof InstanceInvokeExpr) {
                            // System.out.println(currentMethod + " " + targetMethod);
                            Value base = ((InstanceInvokeExpr) invoke).getBase();
                            // System.out.println(base);
                            // System.out.println(in.sMap);

                            boolean isScalar = (scalarList.size() > 0) ? scalarList.get(0) : false;
                            if (targetMethod.isStatic()) isScalar = true;
                            if (!isScalar) {
                                Set<Integer> escapeSet = new HashSet<>();
                                collectReachable(base, in, escapeSet);
                                escaped.addAll(escapeSet);
                                for (int i : escapeSet) {
                                    out.hMap.put(i, new LinkedHashMap<>(16, 0.75f, true));
                                }
                            }

                            Set<Integer> bases = in.sMap.get(base);
                            if (bases == null) {
                                // System.out.println("Bases are null");
                                // System.out.println(currentMethod + " " + targetMethod);
                                continue;
                            }
                            argLines.putIfAbsent(currentMethod, new HashMap<>());
                            Map<Integer, Set<Integer>> currLines = argLines.get(currentMethod);
                            argLines.putIfAbsent(targetMethod, new HashMap<>());
                            Map<Integer, Set<Integer>> tarLines = argLines.get(targetMethod);
                            // System.out.println("Haaa");
                            // System.out.println("This Object " + thisobjID);
                            for (Integer obj : bases) {
                                // System.out.println("Heee");
                                // System.out.println("Base object " + obj);
                                if (thisobjID == -5) {
                                    if (obj < num_args) {
                                        // System.out.println("Here1" + currentMethod);
                                        currLines.putIfAbsent(obj + 1, new HashSet<>());
                                        tarLines.putIfAbsent(0, new HashSet<>());
                                        currLines.get(obj + 1).addAll(tarLines.get(0));
                                        currLines.get(obj + 1).add(lineno);
                                    }
                                }
                                else {
                                    if (obj < num_args + 1) {
                                        // System.out.println("Here2" + currentMethod);
                                        // System.out.println(obj);
                                        currLines.putIfAbsent(obj, new HashSet<>(stmt.getJavaSourceStartLineNumber()));
                                        // System.out.println("Hooo");
                                        tarLines.putIfAbsent(0, new HashSet<>());
                                        currLines.get(obj).addAll(tarLines.get(0));
                                        currLines.get(obj).add(lineno);
                                    }
                                }
                            }
                        }
                        for (int i = 0; i < args.size(); i++) {
                            Value arg = args.get(i);

                            boolean isScalar = (scalarList.size() > i + 1) ? scalarList.get(i + 1) : false;
                            if (!isScalar) {
                                Set<Integer> escapeSet = new HashSet<>();
                                collectReachable(arg, in, escapeSet);
                                escaped.addAll(escapeSet);
                                for (int k : escapeSet) {
                                    out.hMap.put(k, new LinkedHashMap<>(16, 0.75f, true));
                                }
                            }

                            Set<Integer> bases = in.sMap.get(arg);
                            if (bases == null) {
                                // System.out.println("Bases are null");
                                // System.out.println(currentMethod + " " + targetMethod);
                                continue;
                            }
                            argLines.putIfAbsent(currentMethod, new HashMap<>());
                            Map<Integer, Set<Integer>> currLines = argLines.get(currentMethod);
                            argLines.putIfAbsent(targetMethod, new HashMap<>());
                            Map<Integer, Set<Integer>> tarLines = argLines.get(targetMethod);
                            // System.out.println("Haaa");
                            for (Integer obj : bases) {
                                // System.out.println("Heee");
                                if (thisobjID == -5) {
                                    if (obj < num_args) {
                                        // System.out.println("Here1" + currentMethod);
                                        currLines.putIfAbsent(obj + 1, new HashSet<>());
                                        tarLines.putIfAbsent(i, new HashSet<>());
                                        currLines.get(obj + 1).addAll(tarLines.get(i));
                                        currLines.get(obj + 1).add(lineno);
                                    }
                                }
                                else {
                                    if (obj < num_args + 1) {
                                        // System.out.println("Here2" + currentMethod);
                                        // System.out.println(obj);
                                        currLines.putIfAbsent(obj, new HashSet<>(stmt.getJavaSourceStartLineNumber()));
                                        // System.out.println("Hooo");
                                        tarLines.putIfAbsent(i, new HashSet<>());
                                        currLines.get(obj).addAll(tarLines.get(i));
                                        currLines.get(obj).add(lineno);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void flowThrough(Pgraph in, Unit stmt, Pgraph out) {
        out.hMap = in.getHmapcopy();
        out.sMap = in.getSmapcopy();

        if (stmt instanceof JInvokeStmt) {
            handleInvoke(in, (JInvokeStmt) stmt, out);
        }
        if (stmt instanceof JIdentityStmt) {
            handleIdentityStmt((JIdentityStmt) stmt, out);
        }
        if (stmt instanceof JAssignStmt) {
            handleAssignStmt(in, (JAssignStmt) stmt, out);
        }
    }

    @Override
    protected void copy(Pgraph arg0, Pgraph arg1) {
        arg1.hMap = arg0.getHmapcopy();
        arg1.sMap = arg0.getSmapcopy();
    }

    @Override
    protected void merge(Pgraph in1, Pgraph in2, Pgraph out) {
        out.clear();

        if (empty(in1)) {
            out.hMap = in2.getHmapcopy();
            out.sMap = in2.getSmapcopy();
        }
        else if (empty(in2)) {
            out.hMap = in1.getHmapcopy();
            out.sMap = in1.getSmapcopy();
        }
        else {
            out.hMap = mergeHmap(in1.hMap, in2.hMap);
            out.sMap = mergeSmap(in1.sMap, in2.sMap);
        }
    }

    private boolean empty(Pgraph p) {
        return ((p.hMap.size() == 0) && (p.sMap.size() == 0));
    }

    private Map<Value, Set<Integer>> mergeSmap(Map<Value, Set<Integer>> sMap, Map<Value, Set<Integer>> sMap2) {
        if (sMap == null && sMap2 == null) {
            return new LinkedHashMap<>(16, 0.75f, true);
        }
        if (sMap == null) {
            sMap = new LinkedHashMap<>(16, 0.75f, true);
        }
        if (sMap2 == null) {
            sMap2 = new LinkedHashMap<>(16, 0.75f, true);
        }
        Set<Value> keys1 = sMap.keySet();
        Set<Value> keys2 = sMap.keySet();
        Set<Value> allkeys = mergeSet1(keys1, keys2);
        Map<Value, Set<Integer>> mergedSet = new LinkedHashMap<>(16, 0.75f, true);
        for (Value k : allkeys) {
            Set<Integer> i1 = sMap.get(k);
            Set<Integer> i2 = sMap2.get(k);
            Set<Integer> merged = mergeSet(i1, i2);
            mergedSet.put(k, merged);
        }
        return mergedSet;
    }

    private Set<Integer> mergeSet(Set<Integer> s1, Set<Integer> s2) {
        if (s1 == null && s2 == null) {
            Set<Integer> newSet = new HashSet<>();
            return newSet;
        }
        if (s1 == null) {
            s1 = new HashSet<>();
        }
        if (s2 == null) {
            s2 = new HashSet<>();
        }
        Set<Integer> newSet = new HashSet<>(s1);
        if (s1.isEmpty() || s2.isEmpty()) {
            newSet.add(-1);
        }
        newSet.addAll(s2);
        return newSet;
    }

    private <T> Set<T> mergeSet1(Set<T> s1, Set<T> s2) {
        if (s1 == null && s2 == null) {
            Set<T> newSet = new HashSet<>();
            return newSet;
        }
        if (s1 == null) {
            s1 = new HashSet<>();
        }
        if (s2 == null) {
            s2 = new HashSet<>();
        }
        Set<T> newSet = new HashSet<>(s1);
        newSet.addAll(s2);
        return newSet;
    }

    private Map<Integer, Map<SootField, Set<Integer>>> mergeHmap(Map<Integer, Map<SootField, Set<Integer>>> hMap1, Map<Integer, Map<SootField, Set<Integer>>> hMap2) {
        Map<Integer, Map<SootField, Set<Integer>>> mergedMap = new LinkedHashMap<>(16, 0.75f, true);

        Set<Integer> keys1 = hMap1.keySet();
        Set<Integer> keys2 = hMap2.keySet();
        Set<Integer> allkeys = mergeSet1(keys1, keys2);

        for (Integer k : allkeys) {
            Map<SootField, Set<Integer>> map1 = hMap1.get(k);
            Map<SootField, Set<Integer>> map2 = hMap2.get(k);
            if (map1 == null && map2 == null) {
                mergedMap.put(k, new LinkedHashMap<>(16, 0.75f, true));
                continue;
            }
            if (map1 == null) {
                map1 = new LinkedHashMap<>(16, 0.75f, true);
            }
            if (map2 == null) {
                map2 = new LinkedHashMap<>(16, 0.75f, true);
            }
            Set<SootField> innerk1 = map1.keySet();
            Set<SootField> innerk2 = map2.keySet();
            Map<SootField, Set<Integer>> newMap = new LinkedHashMap<>(16, 0.75f, true);
            Set<SootField> merged_inner_keys = mergeSet1(innerk1, innerk2);

            for (SootField inner_key : merged_inner_keys) {
                Set<Integer> v1 = map1.get(inner_key);
                Set<Integer> v2 = map2.get(inner_key);
                Set<Integer> merged = mergeSet(v1, v2);
                newMap.put(inner_key, merged);
            }
            mergedMap.put(k, newMap);
        }

        return mergedMap;
    }

    @Override
    protected Pgraph newInitialFlow() {
        return new Pgraph();
    }
}
