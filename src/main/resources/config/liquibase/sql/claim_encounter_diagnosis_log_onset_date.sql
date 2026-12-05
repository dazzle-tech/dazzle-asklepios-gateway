-- Same log as claim_encounter_diagnosis_log.sql, now with the onset date.
CREATE OR REPLACE FUNCTION public.trg_claim_encounter_diagnosis_log_fn()
RETURNS trigger AS $$
BEGIN

  IF TG_OP = 'INSERT' THEN

    INSERT INTO public.claim_encounter_diagnosis_logs (
      claim_encounter_diagnosis_id,
      operation_type,
      log_date,
      log_by,
      diagnosis_id,
      type,
      suspected,
      major,
      onset_date
    )
    VALUES (
      NEW.id,
      'INSERT',
      now(),
      COALESCE(NEW.last_modified_by, NEW.created_by),
      NEW.diagnosis_id,
      NEW.type,
      NEW.suspected,
      NEW.major,
      NEW.onset_date
    );

    RETURN NEW;
  END IF;

  IF TG_OP = 'UPDATE' THEN

    IF ROW(OLD.*) IS DISTINCT FROM ROW(NEW.*) THEN

      INSERT INTO public.claim_encounter_diagnosis_logs (
        claim_encounter_diagnosis_id,
        operation_type,
        log_date,
        log_by,
        diagnosis_id,
        type,
        suspected,
        major,
        onset_date
      )
      VALUES (
        NEW.id,
        'UPDATE',
        now(),
        COALESCE(NEW.last_modified_by, NEW.created_by),
        NEW.diagnosis_id,
        NEW.type,
        NEW.suspected,
        NEW.major,
        NEW.onset_date
      );

    END IF;

    RETURN NEW;
  END IF;

  RETURN NEW;
END;
$$
LANGUAGE plpgsql;
