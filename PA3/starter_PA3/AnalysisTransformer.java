import java.util.*;
import soot.*;
import soot.dava.internal.AST.ASTTryNode.container;
import soot.jimple.InstanceInvokeExpr;
import soot.jimple.InvokeExpr;
import soot.jimple.NewExpr;
import soot.jimple.Stmt;
import soot.jimple.internal.JAssignStmt;
import soot.jimple.internal.JInvokeStmt;
import soot.jimple.toolkits.callgraph.CallGraph;
import soot.jimple.toolkits.callgraph.Edge;
import soot.toolkits.graph.BriefUnitGraph;
import soot.toolkits.graph.UnitGraph;
// import java.util.Collection.*;

public class AnalysisTransformer extends SceneTransformer {

    public class AllocSite {
        int objId;
        int lineno;
        boolean escapes;
        Set<Integer> usageLines; 
        
        public AllocSite(int id, int line) {
            objId = id;
            lineno = line;
            escapes = false;
            usageLines = new HashSet<>();
        }
    }

    static CallGraph cg;

    @Override
    protected void internalTransform(String phaseName, Map<String, String> options) {
        // Store the call graph once as a static field...
        cg = Scene.v().getCallGraph();

        // First have a list of allocation sites
        // Run Analysis on all methods of all classes
        Map<SootMethod, Boolean> resolvedMap = new HashMap<>();
        Map<SootMethod, List<Boolean>> scalarReplacableMap = new HashMap<>();

        for (SootClass sc : Scene.v().getApplicationClasses()) {
            for (SootMethod method : sc.getMethods()) {
                if (method.isConstructor()) continue;
                resolvedMap.put(method, false);
                scalarReplacableMap.put(method, new ArrayList<>());
            }
        }

        Queue<SootMethod> worklist = new LinkedList<>();

        for (SootClass sc : Scene.v().getApplicationClasses()) {
            for (SootMethod method : sc.getMethods()) {
                if (method.isConstructor()) continue;
                worklist.add(method);
            }
        }

        while(!worklist.isEmpty()) {
            SootMethod method = worklist.poll();
            // System.out.println("Processing method: " + method);
            Body body = method.retrieveActiveBody();
            UnitGraph graph = new BriefUnitGraph(body);

            Analysis analysis = new Analysis(graph, resolvedMap, scalarReplacableMap, cg, method);

            if (!analysis.resolved) {
                // System.out.println("Re-added method: " + method);
                worklist.add(method);
            }
            else {
                // System.out.println("Resolved method: " + method);
            }
        }

        Map<Integer, AllocSite> allocsites = new TreeMap<>();

        for (SootClass sc : Scene.v().getApplicationClasses()) {
            for (SootMethod method : sc.getMethods()) {
                List<AllocSite> thismethod = new ArrayList<>();
                if (method.isConstructor()) continue;
                Body body = method.retrieveActiveBody();
                UnitGraph graph = new BriefUnitGraph(body);

                Analysis analysis = new Analysis(graph, resolvedMap, scalarReplacableMap, cg, method);

                for (Unit unit : body.getUnits()) {
                    if (unit instanceof JAssignStmt) {
                        JAssignStmt stmt = (JAssignStmt) unit;
                        Value rhs = stmt.getRightOp();
                        if (rhs instanceof NewExpr) {
                            int line = stmt.getJavaSourceStartLineNumber();
                            // int col = stmt.getJavaSourceStartColumnNumber();
                            AllocSite site = new AllocSite(line, line);
                            thismethod.add(site);
                            // Pgraph out = analysis.getFlowAfter(unit);
                        }
                    }
                }

                for (AllocSite site : thismethod) {
                    if (analysis.escaped.contains(analysis.lineNoToObjID.get(site.objId))) {
                        site.escapes = true;
                    }
                    else {
                        site.escapes = false;
                    }
                    allocsites.put(site.lineno, site);
                    // if (site.escapes) System.out.println("O" + site.lineno + " = N");
                    // else System.out.println("O" + site.lineno + " = Y");
                }
            }
        }



        for (SootClass sc : Scene.v().getApplicationClasses()) {
            for (SootMethod method : sc.getMethods()) {
                Map<Integer, Set<Integer>> allLines = new HashMap<>();
                Map<SootMethod, Map<Integer, Set<Integer>>> paramLines = Analysis.argLines;
                if (method.isConstructor()) continue;
                Body body = method.retrieveActiveBody();
                UnitGraph graph = new BriefUnitGraph(body);

                Analysis analysis = new Analysis(graph, resolvedMap, scalarReplacableMap, cg, method);

                // System.out.println("====================");
                // System.out.println(method);
                // System.out.println(analysis.ObjIDtolineNo);
                // System.out.println("================");
            
                for (Unit unit : body.getUnits()) {
                    Pgraph in = analysis.getFlowBefore(unit);
                    if (unit instanceof JInvokeStmt) {
                        JInvokeStmt stmt = (JInvokeStmt) unit;
                        int lineno = stmt.getJavaSourceStartLineNumber();
                        InvokeExpr invoke = stmt.getInvokeExpr();
                        if (invoke instanceof InstanceInvokeExpr) {
                            Iterator<Edge> targets = cg.edgesOutOf(stmt);

                            while (targets.hasNext()) {
                                Edge edge = targets.next();
                                SootMethod targetMethod = edge.tgt();
                                if (!resolvedMap.containsKey(targetMethod)) continue;
                                Value base = ((InstanceInvokeExpr) invoke).getBase();
                                List<Value> argList = invoke.getArgs();
                                for (Integer obj : in.sMap.get(base)) {
                                    allLines.putIfAbsent(obj, new HashSet<>());
                                    paramLines.putIfAbsent(targetMethod, new HashMap<>());
                                    allLines.get(obj).addAll(paramLines.get(targetMethod).getOrDefault(0, new HashSet<>()));
                                    allLines.get(obj).add(lineno);
                                }
                                for (int i = 0; i < argList.size(); i++) {
                                    Value arg = argList.get(i);

                                    for (Integer obj : in.sMap.get(arg)) {
                                        allLines.putIfAbsent(obj, new HashSet<>());
                                        paramLines.putIfAbsent(targetMethod, new HashMap<>());
                                        allLines.get(obj).addAll(paramLines.get(targetMethod).getOrDefault(i + 1, new HashSet<>()));
                                        allLines.get(obj).add(lineno);
                                        // System.out.println("---------");
                                        // System.out.println(analysis.ObjIDtolineNo.getOrDefault(obj, -100));
                                        // System.out.println(allLines.get(obj));
                                    }
                                }
                            }
                        }
                    }
                }
                // System.out.println(method);
                // System.out.println(allLines);
                for (Map.Entry<Integer, Set<Integer>> entry : allLines.entrySet()) {
                    int lineno = analysis.ObjIDtolineNo.getOrDefault(entry.getKey(), -100);
                    if (allocsites.containsKey(lineno)) {
                        allocsites.get(lineno).usageLines.addAll(entry.getValue());
                    }
                }
            }
        }

        // System.out.println(Analysis.argLines);

        for (Map.Entry<Integer, AllocSite> entry : allocsites.entrySet()) {
            AllocSite site = entry.getValue();
            if (site.escapes) System.out.println("O" + site.lineno + " = N");
            else {
                System.out.print("O" + site.lineno + " = Y");
                System.out.print("[");
                if (site.usageLines != null && !site.usageLines.isEmpty()){
                    List<Integer> list = new ArrayList<>(site.usageLines);
                    Collections.sort(list);
                    for (int i = 0; i < list.size(); i++) {
                        System.out.print(list.get(i));
                        if (i != list.size() - 1) {
                            System.out.print(",");
                        }
                    }
                }
                System.out.println("]");
            }
        }
        // System.out.println(scalarReplacableMap);
    }

    void handleMainMethod(SootMethod myMethod) {
        // Get the body
        Body body = myMethod.getActiveBody();
        
        // Iterate over statements
        for (Unit u : body.getUnits()) {
            Stmt stmt = (Stmt) u;
            int lineNumber = stmt.getJavaSourceStartLineNumber();
            
            // If a statement contains a call expression, find and print its call targets.
            if (stmt.containsInvokeExpr()) {
                System.out.println("Call site found: " + stmt + "@" + lineNumber);
                Iterator<Edge> targets = cg.edgesOutOf(stmt);
                
                while (targets.hasNext()) {
                    Edge edge = targets.next();
                    SootMethod targetMethod = edge.tgt();
                    System.out.println("  -> Potential target: " + targetMethod.getSignature());
                }
            }
        }

    }
}
