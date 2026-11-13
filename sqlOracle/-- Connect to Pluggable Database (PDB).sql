-- Connect to Pluggable Database (PDB)
ALTER SESSION SET CONTAINER = ORCLPDB1;

-- 1. Create table with XMLType stored as Binary XML
CREATE TABLE CORE_BANKING.RECORD_XML (
    RECID VARCHAR2(200) PRIMARY KEY,
    XMLDATA XMLTYPE
) XMLTYPE COLUMN XMLDATA STORE AS BINARY XML;

-- 2. Add supplemental logging so Debezium can capture full XML changes
ALTER TABLE CORE_BANKING.RECORD_XML ADD SUPPLEMENTAL LOG DATA (ALL) COLUMNS;

-- 3. Insert sample XML records
INSERT INTO CORE_BANKING.RECORD_XML (RECID, XMLDATA)
VALUES (
    'RECID-01', 
    XMLType('<?xml version="1.0"?><data><name>John Doe</name><role>Architect</role></data>')
);

COMMIT;