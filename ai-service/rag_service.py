"""
Cross-Modal RAG service: extracts text from student-uploaded PDFs,
retrieves relevant course video transcript segments, and generates cited answers.
"""

import io
import re
from typing import List, Dict, Optional
from pypdf import PdfReader

from gemini_rotator import GeminiKeyRotator
from transcript_loader import fetch_youtube_transcript, group_transcript_chunks


def extract_text_from_pdf(pdf_bytes: bytes) -> str:
    if not pdf_bytes:
        return ""
    try:
        reader = PdfReader(io.BytesIO(pdf_bytes))
        pages = []
        for page in reader.pages:
            text = page.extract_text()
            if text and text.strip():
                pages.append(text.strip())
        return "\n\n".join(pages).strip()
    except Exception as e:
        raise ValueError(f"Failed to parse uploaded PDF: {e}")


def _tokenize(text: str) -> set:
    return set(re.findall(r"[a-z0-9]+", (text or "").lower()))


def search_relevant_chunks(question: str, pdf_text: str, chunks: List[Dict], top_k: int = 5) -> List[Dict]:
    if not chunks:
        return []
    query_tokens = _tokenize(question) | _tokenize(pdf_text[:1000])
    if not query_tokens:
        return chunks[:top_k]

    scored = []
    for idx, chunk in enumerate(chunks):
        chunk_tokens = _tokenize(chunk.get("text", ""))
        overlap = len(query_tokens.intersection(chunk_tokens))
        scored.append((overlap, -idx, chunk))

    scored.sort(reverse=True)
    return [item[2] for item in scored[:top_k]]


def parse_raw_transcript_lines(raw_text: str, lecture_title: str = "Course Lecture") -> List[Dict]:
    """Converts plain or timestamped transcript text into RAG chunks when no YouTube videoId is used."""
    if not raw_text or not raw_text.strip():
        return []
    chunks = []
    for i, line in enumerate(raw_text.splitlines()):
        cleaned = line.strip()
        if not cleaned:
            continue
        match = re.match(r"^\[?(\d{1,2}:\d{2}(?::\d{2})?)\]?\s*[-:]?\s*(.+)$", cleaned)
        if match:
            ts, body = match.group(1), match.group(2)
        else:
            ts, body = f"{i:02d}:00", cleaned
        chunks.append({
            "lecture_title": lecture_title,
            "video_id": "",
            "timestamp": ts,
            "start_seconds": 0,
            "text": body,
        })
    return chunks


def answer_with_rag(
    question: str,
    pdf_text: str = "",
    video_id: Optional[str] = None,
    lecture_title: str = "Course Lecture",
    transcript_text: Optional[str] = None,
    course_title: str = "Course Content",
    rotator: Optional[GeminiKeyRotator] = None,
) -> Dict:
    raw_chunks: List[Dict] = []
    if video_id:
        raw_lines = fetch_youtube_transcript(video_id, lecture_title)
        raw_chunks = group_transcript_chunks(raw_lines, window_size=8)
    if not raw_chunks and transcript_text:
        raw_chunks = parse_raw_transcript_lines(transcript_text, lecture_title)

    matched = search_relevant_chunks(question, pdf_text, raw_chunks, top_k=5)

    citations = [
        {
            "lectureTitle": c.get("lecture_title", lecture_title),
            "timestamp": c.get("timestamp", "00:00"),
            "startSeconds": c.get("start_seconds", 0),
            "excerpt": c.get("text", "")[:220],
        }
        for c in matched
    ]

    context_block = "\n".join(
        f"- [{c.get('lecture_title', lecture_title)} @ {c.get('timestamp', '00:00')}]: {c.get('text', '')}"
        for c in matched
    ) or "No timestamped transcript chunks were available for this lecture."

    prompt = f"""You are an AI Teaching Assistant for "{course_title}".
A student is asking a question and may have attached a PDF excerpt.

Answer ONLY using the grounded Course Video Transcript excerpts below.
Always cite the lecture title and exact timestamp ([mm:ss]) where the concept is discussed.
If the transcript context does not cover the question, state that clearly instead of guessing.

=== Grounded Course Video Transcripts ===
{context_block}

=== Student Uploaded PDF Excerpt ===
{pdf_text[:2000] if pdf_text else "No PDF uploaded."}

=== Student Question ===
{question}
"""

    active_rotator = rotator or GeminiKeyRotator()
    if active_rotator.is_configured():
        try:
            answer = active_rotator.generate_content(prompt)
            return {
                "question": question,
                "answer": answer,
                "citations": citations,
                "pdfCharactersExtracted": len(pdf_text),
                "mode": "GEMINI_RAG",
            }
        except Exception as e:
            print(f"[RAG Warning] Gemini unavailable ({e}), returning grounded excerpt fallback.")

    fallback_excerpt = matched[0]["text"] if matched else (pdf_text[:300] or course_title)
    fallback_ts = matched[0]["timestamp"] if matched else "00:00"
    return {
        "question": question,
        "answer": (
            f"Based on **{lecture_title}** (`{course_title}`) at `[{fallback_ts}]`:\n\n"
            f"> {fallback_excerpt}\n\n"
            f"Regarding \"{question}\", review the cited lecture timestamp above for the instructor's full walkthrough."
        ),
        "citations": citations,
        "pdfCharactersExtracted": len(pdf_text),
        "mode": "DETERMINISTIC_FALLBACK",
    }