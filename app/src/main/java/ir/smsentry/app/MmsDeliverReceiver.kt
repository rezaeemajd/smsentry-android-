package ir.smsentry.app

import com.android.mms.transaction.PushReceiver

/**
 * The library receiver parses WAP Push NotificationInd PDUs, creates the
 * Telephony MMS notification row, and starts carrier-aware retrieval.
 */
class MmsDeliverReceiver : PushReceiver()
