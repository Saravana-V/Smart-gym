# MongoDB backup and recovery

## Local backup

For a running standalone/local MongoDB deployment:

```powershell
mongodump --uri="mongodb://localhost:27017/smartgym" --out="C:\smartgym-backups\<yyyy-mm-dd>"
```

Store backups outside the application directory and test restoration periodically.

## Restore

To restore into an empty or intended recovery database:

```powershell
mongorestore --uri="mongodb://localhost:27017/smartgym" --drop "C:\smartgym-backups\<yyyy-mm-dd>\smartgym"
```

`--drop` removes existing collections in the target database. Confirm the target URI and take a
fresh backup before restoring.

## Production recommendations

- Prefer MongoDB Atlas snapshots or an equivalent managed backup product.
- Encrypt backups and restrict access.
- Retain daily backups and a longer weekly/monthly schedule.
- Restore periodically in a separate environment and verify the gym data.
- Back up MongoDB plus application configuration (without secrets); credentials remain in environment variables.
- Monitor backup failures and document the recovery point objective (RPO) and recovery time objective (RTO).
