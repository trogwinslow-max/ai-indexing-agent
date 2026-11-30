import base64, json, os
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel
from openai import OpenAI

app = FastAPI(title="FamilySearch Review Agent")
client = OpenAI(api_key=os.environ.get("OPENAI_API_KEY"))
TOKEN = os.environ.get("AGENT_TOKEN")

PROMPT = """
You review one highlighted candidate name in a historical record screenshot.
Examine the highlighted text and original handwriting. Use surrounding fields only as supporting context.
Choose exactly one action:
match = candidate spelling is clearly supported by handwriting.
edit = handwriting clearly supports a different spelling; supply corrected_name.
not_a_person = highlighted text is clearly a place, occupation, title, abbreviation, or other non-person item.
stop = unclear, clipped, obscured, ambiguous, conflicting, or controls/context cannot be confidently identified.
Never guess from family context, never expand initials, and never turn a place into a person.
Be conservative. Require confidence >= 0.94 for match/edit and >= 0.97 for not_a_person.
Return JSON only with action, confidence, corrected_name, reason, observed_candidate, transcription_evidence.
For non-edit actions corrected_name must be empty.
"""

class Payload(BaseModel):
    image_base64: str

@app.post("/analyze")
def analyze(data: Payload, authorization: str | None = Header(default=None)):
    if not TOKEN or authorization != "Bearer " + TOKEN:
        raise HTTPException(401, "Unauthorized")
    try:
        base64.b64decode(data.image_base64, validate=True)
    except Exception:
        raise HTTPException(400, "Invalid image")
    if len(data.image_base64) > 10_000_000:
        raise HTTPException(413, "Image too large")
    response = client.chat.completions.create(
        model="gpt-4.1-mini",
        temperature=0,
        response_format={"type":"json_object"},
        messages=[
            {"role":"system","content":PROMPT},
            {"role":"user","content":[
                {"type":"text","text":"Analyze the active Get Involved review screen. Return one conservative decision."},
                {"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+data.image_base64,"detail":"high"}}
            ]}
        ]
    )
    result = json.loads(response.choices[0].message.content)
    action = result.get("action")
    confidence = float(result.get("confidence", 0))
    if action not in {"match","edit","not_a_person","stop"}:
        return {"action":"stop","confidence":0,"corrected_name":"","reason":"Invalid model response."}
    if (action in {"match","edit"} and confidence < .94) or (action == "not_a_person" and confidence < .97):
        result["action"] = "stop"
    if result.get("action") == "edit" and not str(result.get("corrected_name","")).strip():
        result["action"] = "stop"
    return result

@app.get("/health")
def health():
    return {"status":"ok"}
