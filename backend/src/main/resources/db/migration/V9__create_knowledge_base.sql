-- Knowledge base documents and embedded text chunks for grounded RAG replies with citations.
-- Lives in the "ai" schema created by V1, while Flyway still owns all migrations and constraints.

CREATE TABLE ai.kb_documents (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title           varchar(200) NOT NULL,
    source_type     varchar(20)  NOT NULL,
    file_name       varchar(255),
    content_type    varchar(100),
    category_id     bigint       REFERENCES public.categories (id) ON DELETE SET NULL,
    -- Lowercase hex SHA-256 of the document content for deduplication and re-index checks.
    checksum_sha256 varchar(64),
    active          boolean      NOT NULL DEFAULT true,
    chunk_count     integer      NOT NULL DEFAULT 0,
    created_by      bigint       REFERENCES public.users (id) ON DELETE SET NULL,
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,

    CONSTRAINT kb_documents_title_check CHECK (title = btrim(title) AND title <> ''),
    CONSTRAINT kb_documents_source_type_check CHECK (source_type IN ('TXT', 'MD', 'PDF', 'ARTICLE')),
    CONSTRAINT kb_documents_file_name_check
        CHECK (file_name IS NULL OR (file_name = btrim(file_name) AND file_name <> '')),
    CONSTRAINT kb_documents_content_type_check
        CHECK (content_type IS NULL OR (content_type = btrim(content_type) AND content_type <> '')),
    CONSTRAINT kb_documents_checksum_sha256_check
        CHECK (checksum_sha256 IS NULL OR checksum_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT kb_documents_chunk_count_check CHECK (chunk_count >= 0)
);

CREATE INDEX kb_documents_active_idx ON ai.kb_documents (active);
CREATE INDEX kb_documents_category_id_idx ON ai.kb_documents (category_id);
CREATE INDEX kb_documents_created_by_idx ON ai.kb_documents (created_by);
CREATE INDEX kb_documents_checksum_sha256_idx ON ai.kb_documents (checksum_sha256);
CREATE INDEX kb_documents_created_at_idx ON ai.kb_documents (created_at DESC);

CREATE TABLE ai.kb_chunks (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id   bigint       NOT NULL REFERENCES ai.kb_documents (id) ON DELETE CASCADE,
    chunk_index   integer      NOT NULL,
    -- Optional heading or page label for precise source citations; empty string when unavailable.
    section_title varchar(200) NOT NULL DEFAULT '',
    content       text         NOT NULL,
    char_count    integer      NOT NULL,
    -- Matches EMBEDDING_DIM=768 (V1 baseline, Gemini embeddings, and nomic-embed-text).
    embedding     vector(768)  NOT NULL,
    -- Maintained automatically by PostgreSQL for hybrid/keyword retrieval alongside vector search.
    search_vector tsvector GENERATED ALWAYS AS (
        to_tsvector('english', coalesce(section_title, '') || ' ' || content)
    ) STORED,
    created_at    timestamptz  NOT NULL,
    updated_at    timestamptz  NOT NULL,

    CONSTRAINT kb_chunks_document_chunk_index_key UNIQUE (document_id, chunk_index),
    CONSTRAINT kb_chunks_chunk_index_check CHECK (chunk_index >= 0),
    CONSTRAINT kb_chunks_section_title_check CHECK (section_title = btrim(section_title)),
    CONSTRAINT kb_chunks_content_check CHECK (content = btrim(content) AND content <> ''),
    CONSTRAINT kb_chunks_char_count_check CHECK (char_count > 0)
);

-- PostgreSQL does not index foreign keys automatically; needed for cascade deletes and per-document lookups.
CREATE INDEX kb_chunks_document_id_idx ON ai.kb_chunks (document_id);
-- HNSW builds incrementally and stays accurate even when created on an empty table (unlike IVFFlat).
CREATE INDEX kb_chunks_embedding_hnsw_idx ON ai.kb_chunks USING hnsw (embedding vector_cosine_ops);
-- Keyword full-text search index over section_title and content.
CREATE INDEX kb_chunks_search_vector_idx ON ai.kb_chunks USING gin (search_vector);
