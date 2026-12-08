package main

import (
	"testing"

	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

func TestReadElsewhere(t *testing.T) {
	receipt := func(kind types.ReceiptType, mine bool) *events.Receipt {
		return &events.Receipt{MessageSource: types.MessageSource{IsFromMe: mine}, Type: kind}
	}
	if !readElsewhere(receipt(types.ReceiptTypeReadSelf, false)) || !readElsewhere(receipt(types.ReceiptTypeRead, true)) {
		t.Fatal("a read on our own device was missed")
	}
	if readElsewhere(receipt(types.ReceiptTypeRead, false)) || readElsewhere(receipt(types.ReceiptTypeDelivered, true)) {
		t.Fatal("somebody else's read, or a delivery, counted as ours")
	}
}
