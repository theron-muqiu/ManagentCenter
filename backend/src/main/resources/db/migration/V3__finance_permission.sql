INSERT INTO sys_permission(code,name,type,parent_id,route_path,sort_order,created_at)
SELECT 'menu:finance','记账管理',0,NULL,'/finance',2,UTC_TIMESTAMP(3)
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code='menu:finance');

ALTER TABLE sys_operation_log DROP CHECK chk_operation_type;

ALTER TABLE sys_operation_log ADD CONSTRAINT chk_operation_type CHECK (operation_type BETWEEN 0 AND 8);
