package com.physiotrack.qa.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    fun encode(cs: List<Client>, aps: List<Appointment>, rs: List<PackageRenewal>): String {
        val root = JSONObject().put("format", "PhysioTrackQA").put("version", 1)
        root.put("clients", JSONArray().apply { cs.forEach { put(JSONObject().apply { put("id",it.id);put("name",it.name);put("phone",it.phone);put("sessionType",it.sessionType);put("visitType",it.visitType);put("location",it.location);put("totalSessions",it.totalSessions);put("sessionsRemaining",it.sessionsRemaining);put("advanceQar",it.advanceQar);put("packageStart",it.packageStart);put("createdAt",it.createdAt) }) } })
        root.put("appointments", JSONArray().apply { aps.forEach { put(JSONObject().apply { put("id",it.id);put("clientId",it.clientId);put("scheduledAt",it.scheduledAt);put("status",it.status);put("sessionNote",it.sessionNote);put("createdAt",it.createdAt) }) } })
        root.put("renewals", JSONArray().apply { rs.forEach { put(JSONObject().apply { put("id",it.id);put("clientId",it.clientId);put("totalSessions",it.totalSessions);put("advanceQar",it.advanceQar);put("startDate",it.startDate);put("createdAt",it.createdAt) }) } })
        return root.toString(2)
    }
    fun decode(json: String): Triple<List<Client>,List<Appointment>,List<PackageRenewal>> {
        val root = JSONObject(json); require(root.getString("format") == "PhysioTrackQA")
        val cs = buildList { val a=root.getJSONArray("clients"); for(i in 0 until a.length()){ val o=a.getJSONObject(i); add(Client(o.getLong("id"),o.getString("name"),o.getString("phone"),o.getString("sessionType"),o.getString("visitType"),o.optString("location"),o.getInt("totalSessions"),o.getInt("sessionsRemaining"),o.getDouble("advanceQar"),o.getLong("packageStart"),o.optLong("createdAt"))) } }
        val aps = buildList { val a=root.getJSONArray("appointments"); for(i in 0 until a.length()){val o=a.getJSONObject(i);add(Appointment(o.getLong("id"),o.getLong("clientId"),o.getLong("scheduledAt"),o.getString("status"),o.optString("sessionNote"),o.optLong("createdAt")))} }
        val rs = buildList { val a=root.optJSONArray("renewals") ?: JSONArray();for(i in 0 until a.length()){val o=a.getJSONObject(i);add(PackageRenewal(o.getLong("id"),o.getLong("clientId"),o.getInt("totalSessions"),o.getDouble("advanceQar"),o.getLong("startDate"),o.optLong("createdAt")))} }
        return Triple(cs,aps,rs)
    }
}
