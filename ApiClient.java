package com.wingman.assistant;

import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

final class ApiClient {
    static JSONObject suggest(String base,String token,JSONObject payload) throws Exception {
        HttpURLConnection conn=(HttpURLConnection)new URL(base+"/suggest").openConnection();
        try {
            conn.setRequestMethod("POST");conn.setConnectTimeout(10000);conn.setReadTimeout(50000);conn.setInstanceFollowRedirects(false);conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json; charset=UTF-8");if(!token.isEmpty())conn.setRequestProperty("Authorization","Bearer "+token);
            try(java.io.OutputStream out=conn.getOutputStream()){out.write(payload.toString().getBytes(StandardCharsets.UTF_8));}
            int status=conn.getResponseCode();if(status!=200)throw new java.io.IOException("Backend returned HTTP "+status+". Check server and settings.");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){out.write(buffer,0,n);if(out.size()>65536)throw new java.io.IOException("Response too large");}return new JSONObject(out.toString("UTF-8"));}
        }finally{conn.disconnect();}
    }
}
