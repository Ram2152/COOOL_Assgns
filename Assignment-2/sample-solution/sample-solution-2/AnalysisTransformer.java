import java.util.*;
import soot.*;
import soot.jimple.AnyNewExpr;
import soot.jimple.AssignStmt;
import soot.jimple.InstanceFieldRef;
import soot.jimple.Ref;
import soot.jimple.internal.JAssignStmt;
import soot.jimple.internal.JNewExpr;
import soot.toolkits.graph.*;
import soot.toolkits.scalar.BackwardFlowAnalysis;
import soot.toolkits.scalar.FlowSet;

public class AnalysisTransformer extends BodyTransformer {

    private Map<String, List<String>> redundancyMap = new TreeMap<>();

    public void myPrint(Object toPrint)
    {
        // System.out.println(toPrint.toString());
    }

    public void pr() {
        // System.out.println("Printing Redundancies");
        for (String method : redundancyMap.keySet())
        {
            System.out.println(method);
            List<String> redundancies = redundancyMap.get(method);
            for (String r : redundancies)
            {
                System.out.println(r);
            }
        }
    }

    @Override
    protected void internalTransform(Body body, String phaseName, Map<String, String> options) {
        if (body.getMethod().isConstructor())
        {
            return;
        }
        SootMethod method = body.getMethod();
        String className = method.getDeclaringClass().getName();
        String methodName = method.getName();
        String key = className + ":" + methodName;
        

        UnitGraph g = new BriefUnitGraph(body);
        Analysis analyzer = new Analysis(g);
        for (Unit unit : g)
        {
            // System.out.println(unit);
            Pgraph in = analyzer.getFlowBefore(unit);
            Pgraph out = analyzer.getFlowAfter(unit);

            myPrint("===========");
            myPrint(unit.getJavaSourceStartLineNumber());
            myPrint(unit);
            myPrint("===========");

            int line = unit.getJavaSourceStartLineNumber();
            if (!(unit instanceof AssignStmt))
            {
                continue;
            }
            AssignStmt stmt = (AssignStmt) unit;
            Value lval = stmt.getLeftOp();
            Value rval = stmt.getRightOp();

            if (!(lval instanceof Local) || !(rval instanceof InstanceFieldRef))
            {
                continue;
            }

            Value l = (Value) lval;
            InstanceFieldRef fr = (InstanceFieldRef) rval;
            Value base = (Value) fr.getBase();
            SootField field = fr.getField();

            if (field.isStatic())
            {
                continue;
            }
            Set<Integer> baseobjs = in.sMap.getOrDefault(base, new HashSet<>());
            Set<Integer> possible_load_pts = new HashSet<>();
            myPrint("Reached Here");
            myPrint("===========");
            myPrint(unit.getJavaSourceStartLineNumber());
            myPrint(unit);
            myPrint(in);
            myPrint("===========");

            for (int objId : baseobjs)
            {
                if (!in.hMap.keySet().contains(objId))
                {
                    possible_load_pts.add(-1);
                    myPrint("discarded due to no obj in hmap");
                    continue;
                }
                Map<SootField, Set<Integer>> fmap = in.hMap.get(objId);
                if (fmap.size() == 0)
                {
                    possible_load_pts.add(-1);
                    myPrint("Dicarded due to empty field map");
                    continue;
                }
                if (fmap.containsKey(field))
                {
                    possible_load_pts.addAll(fmap.getOrDefault(field, new HashSet<>()));
                }
                else
                {
                    myPrint("discarded since did not find field");
                    possible_load_pts.add(-1);
                }
            }
            myPrint("Possible Load Points");
            myPrint(possible_load_pts);

            if (possible_load_pts.size() != 1 || possible_load_pts.contains(-1))
            {
                continue;
            }

            for (Map.Entry<Value, Set<Integer>> entry : in.sMap.entrySet())
            {
                Local localvar = (Local) entry.getKey();
                Set<Integer> localPts = entry.getValue();
                myPrint(localvar);
                myPrint(localPts);
                myPrint(localvar.getName().startsWith("$"));
                myPrint(localPts.equals(possible_load_pts));
                if (!localvar.getName().startsWith("$") && localPts.equals(possible_load_pts))
                {
                    myPrint("Adding redundancy");
                    List<String> redundancies = redundancyMap.computeIfAbsent(key, k -> new ArrayList<>());
                    redundancies.add(line + ":" + rval + " " + localvar);
                    break;
                }
            }
        }

        for (Unit unit : g)
        {
            myPrint(unit);
        }

        
    }
}
