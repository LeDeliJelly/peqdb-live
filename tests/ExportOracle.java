package app.peqdblive;
import org.json.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class ExportOracle{
    public static void main(String[] args)throws Exception{
        JSONObject result=new JSONObject(new String(Files.readAllBytes(Paths.get("tests/fixtures/peqdb-result.json")),StandardCharsets.UTF_8));
        JSONObject state=new JSONObject();state.put("correction",result.getJSONArray("filters"));state.put("preference",new JSONArray());
        JSONObject bundle=new JSONObject();bundle.put("schemaVersion",1);bundle.put("state",state);bundle.put("result",result);
        Map<String,String> files=EqLibrary.exports(bundle);
        if(files.size()!=8)throw new AssertionError("Missing exports");
        if(!files.get("10-band.txt").equals(result.getJSONObject("apo").getString("10")))throw new AssertionError("10 band content changed");
        if(!files.get("15-band.txt").equals(result.getJSONObject("apo").getString("15")))throw new AssertionError("15 band content changed");
        if(!files.get("Wavelet.txt").equals(result.getJSONObject("extra").getJSONObject("Wavelet").getString("data")))throw new AssertionError("Wavelet content changed");
        if(!files.get("Poweramp.json").equals(result.getJSONObject("extra").getJSONObject("Poweramp").getString("data")))throw new AssertionError("Poweramp content changed");
        String[][] curves={{"_Diffuse Field","Diffuse-field.txt"},{"Your EQ Target","Your-EQ-target.txt"},{"Original Response","Original-response.txt"},{"Equalized Response","Equalized-response.txt"}};
        for(String[] curve:curves){String[] rows=files.get(curve[1]).trim().split("\\n");if(rows.length!=result.getJSONArray("x").length())throw new AssertionError(curve[0]);
            for(int i=0;i<rows.length;i++){String[] values=rows[i].split("\\t");if(Double.parseDouble(values[0])!=result.getJSONArray("x").getDouble(i)||Double.parseDouble(values[1])!=result.getJSONObject("targets").getJSONArray(curve[0]).getDouble(i))throw new AssertionError("Curve data changed");}}
        result.getJSONObject("targets").remove("Original Response");try{EqLibrary.exports(bundle);throw new AssertionError("Accepted missing curve");}catch(JSONException expected){}
        System.out.println("All 8 real PEQDB exports verified, including all 384 frequency/amplitude pairs per curve; missing data rejected");
    }
}
