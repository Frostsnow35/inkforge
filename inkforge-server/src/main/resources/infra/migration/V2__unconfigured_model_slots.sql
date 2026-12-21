-- Only clear unconfigured legacy placeholders; preserve user-configured mappings.
UPDATE t_model_config
SET model_name = '', updated_at = NOW()
WHERE provider_id = 0;
